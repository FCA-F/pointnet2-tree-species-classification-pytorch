package com.example.library.borrow.service.impl;

import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.example.library.common.BusinessException;
import com.example.library.common.Result;
import com.example.library.book.entity.Book;
import com.example.library.borrow.entity.BorrowRecord;
import com.example.library.book.mapper.BookMapper;
import com.example.library.borrow.mapper.BorrowRecordMapper;
import com.example.library.borrow.service.BorrowRecordService;
import com.example.library.borrow.service.BorrowHotspotService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.concurrent.TimeUnit;

@Service
public class BorrowRecordServiceImpl
        extends ServiceImpl<BorrowRecordMapper, BorrowRecord>
        implements BorrowRecordService {

    private final BookMapper bookMapper;
    private final RedissonClient redissonClient;
    private final BorrowHotspotService borrowHotspotService;

    public BorrowRecordServiceImpl(
            BookMapper bookMapper,
            RedissonClient redissonClient,
            BorrowHotspotService borrowHotspotService
    ) {
        this.bookMapper = bookMapper;
        this.redissonClient = redissonClient;
        this.borrowHotspotService = borrowHotspotService;
    }

    @Override
    @Transactional
    public Result<Void> borrowBook(Long userId, Long bookId) {

        //用户级锁：同一个用户借同一本书，使用同一把锁。例如：library:lock:borrow:user:1:book:10
        String lockKey =
                "library:lock:borrow:user:"
                        + userId
                        + ":book:"
                        + bookId;

        RLock userLock = redissonClient.getLock(lockKey);

        boolean locked = false;

        try {
            // 第一层：同一用户借同一本书，使用用户级锁
            locked = userLock.tryLock(3, TimeUnit.SECONDS);

            if (!locked) {
                throw new BusinessException(
                        409,
                        "请勿重复提交借阅请求，请稍后重试"
                );
            }

            /*
             * 先注册用户锁的事务完成回调。
             * 如果后面的热点判断或图书锁获取失败，
             * 用户锁仍然可以在事务结束后释放。
             */
            registerUnlockAfterTransaction(userLock);

            // 统计当前图书的借阅请求，并判断是否为热点图书
            boolean hot = borrowHotspotService.recordRequestAndIsHot(bookId);

            if (hot) {
                // 第二层：热点图书使用图书级锁
                String bookLockKey =
                        "library:lock:borrow:book:"
                                + bookId;

                RLock bookLock = redissonClient.getLock(bookLockKey);

                boolean bookLocked = bookLock.tryLock(
                        3,
                        TimeUnit.SECONDS
                );

                if (!bookLocked) {
                    throw new BusinessException(
                            409,
                            "当前图书借阅人数较多，请稍后重试"
                    );
                }

                /*
                 * 热点图书锁也必须在事务完成后释放。
                 * 不能在这里直接 unlock。
                 */
                registerUnlockAfterTransaction(bookLock);
            }

            Book book = bookMapper.selectById(bookId);

            if (book == null) {
                throw new BusinessException(
                        404,
                        "图书不存在"
                );
            }

            // 检查当前用户是否已经借阅这本书
            boolean alreadyBorrowed = lambdaQuery()
                    .eq(BorrowRecord::getUserId, userId)
                    .eq(BorrowRecord::getBookId, bookId)
                    .eq(BorrowRecord::getStatus, 1)
                    .exists();

            if (alreadyBorrowed) {
                throw new BusinessException(
                        400,
                        "你已借阅该图书，不能重复借阅"
                );
            }

            // 先原子扣减库存
            int updated = bookMapper.decreaseStock(bookId);

            if (updated <= 0) {
                throw new BusinessException(
                        400,
                        "库存不足，无法借阅"
                );
            }

            // 扣库存成功后，再保存借阅记录
            BorrowRecord record = new BorrowRecord();
            record.setUserId(userId);
            record.setBookId(bookId);
            record.setBorrowTime(LocalDateTime.now());
            record.setStatus(1);
            record.setCreateTime(LocalDateTime.now());
            record.setUpdateTime(LocalDateTime.now());

            boolean saved = save(record);

            if (!saved) {
                throw new BusinessException(
                        500,
                        "借阅记录保存失败"
                );
            }

            return Result.success();

        } catch (InterruptedException e) {
            //恢复线程中断状态
            Thread.currentThread().interrupt();

            throw new BusinessException(
                    503,
                    "借阅请求被中断，请稍后重试"
            );
        }
    }



    @Override
    @Transactional
    public Result<Void> returnBook(Long userId, Long recordId) {

        String lockKey =
                "library:lock:return:user:"
                        + userId
                        + ":record:"
                        + recordId;

        RLock lock = redissonClient.getLock(lockKey);

        boolean locked = false;

        try {
            // 最多等待 3 秒获取锁
            locked = lock.tryLock(3, TimeUnit.SECONDS);

            if (!locked) {
                throw new BusinessException(
                        409,
                        "归还请求处理中，请稍后再试"
                );
            }

            // 事务提交或回滚后释放 Redis 锁
            registerUnlockAfterTransaction(lock);

            //必须在获取锁之后重新查询借阅记录。
            BorrowRecord record = getById(recordId);

            if (record == null) {
                throw new BusinessException(
                        404,
                        "借阅记录不存在"
                );
            }

            // 防止用户归还别人的借阅记录
            if (!userId.equals(record.getUserId())) {
                throw new BusinessException(
                        403,
                        "不能归还别人的借阅记录"
                );
            }

            // 2 表示已归还
            if (Integer.valueOf(2).equals(record.getStatus())) {
                throw new BusinessException(
                        400,
                        "该图书已经归还"
                );
            }

            Book book = bookMapper.selectById(record.getBookId());

            if (book == null) {
                throw new BusinessException(
                        404,
                        "图书不存在"
                );
            }

            LocalDateTime now = LocalDateTime.now();

            // 更新借阅记录状态
            record.setStatus(2);
            record.setReturnTime(now);
            record.setUpdateTime(now);

            boolean recordUpdated = updateById(record);

            if (!recordUpdated) {
                throw new BusinessException(
                        500,
                        "还书记录更新失败"
                );
            }

            // 增加图书库存
            int bookUpdated = bookMapper.increaseStock(record.getBookId());

            if (bookUpdated <= 0) {
                throw new BusinessException(
                        500,
                        "图书库存更新失败"
                );
            }

            return Result.success();

        } catch (InterruptedException e) {
            // 恢复线程中断状态
            Thread.currentThread().interrupt();

            throw new BusinessException(
                    503,
                    "还书请求被中断，请稍后重试"
            );
        }
    }

    private void registerUnlockAfterTransaction(RLock lock) {

        //TransactionSynchronizationManager.isSynchronizationActive()
        //borrowBook方法上加了@Transactional，正常情况下返回 true，如果事务失效了返回 false
        if (!TransactionSynchronizationManager
                .isSynchronizationActive()) {

            if (lock.isHeldByCurrentThread()) {//如果有多台服务器，是本服务器才能解锁
                lock.unlock();
            }

            throw new IllegalStateException(
                    "借阅事务未生效，无法安全释放 Redis 锁"
            );
        }

        //这个事务全部做完（不管是成功保存，还是出错回滚），执行里面的代码
        TransactionSynchronizationManager
                .registerSynchronization(
                        new TransactionSynchronization() {

                            //事务结束执行
                            @Override
                            public void afterCompletion(
                                    int status
                            ) {
                                if (lock.isHeldByCurrentThread()) {
                                    lock.unlock();
                                }
                            }
                        }
                );
    }

    @Override
    public List<BorrowRecord> listMyRecords(Long userId) {
        return lambdaQuery()
                .eq(BorrowRecord::getUserId, userId)
                .orderByDesc(BorrowRecord::getBorrowTime)
                .list();
    }
}

