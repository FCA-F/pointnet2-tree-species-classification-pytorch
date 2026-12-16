
Spring AOP 完整知识文档

一、AOP 是什么

AOP（Aspect-Oriented Programming，面向切面编程） 是一种编程范式，把散落在业务各处的横切关注点（日志、事务、权限、限流、监控、缓存）抽取出来集中管理，实现无侵入增强。

解决的问题：

• 不用 AOP：每个方法手写日志、判权限、开事务 → 重复、耦合、难维护

• 用了 AOP：业务方法保持干净，横切逻辑集中在切面里 → 解耦、复用

核心心法（串起全部知识的一句话）：

Spring 的所有 AOP 魔法，都发生在「容器 → 代理」这道工序里。没经过代理的对象，享受不到任何增强。

二、核心概念

术语 英文 通俗解释 对应代码

切面 Aspect 横切逻辑的载体（@Aspect 类） OperationLogAspect

连接点 JoinPoint 程序执行中可被拦截的点（Spring 只支持方法执行） 被拦截的方法调用现场

切点 Pointcut 筛选规则，决定拦哪些连接点 @annotation(operationLog)

通知 Advice 何时 + 干啥 @Around 方法体

目标对象 Target 被代理的原始对象 UserController 实例

织入 Weaving 把切面应用到目标、生成代理的过程 启动阶段完成

引入 Introduction 给目标类动态加方法/接口（冷门） —

切面 = 切点（在哪切）+ 通知（切了干啥）

三、五种通知类型

通知 注解 执行时机 能否干预目标方法

前置 @Before 方法执行前 不能（除非抛异常中断）

最终（后置） @After 方法执行后（无论成败，= finally） 不能

返回 @AfterReturning 正常返回后 能拿返回值、可加工

异常 @AfterThrowing 抛异常后 能拿异常对象

环绕 @Around 包住整个方法 最强：阻止/改参/改返回/重试/计时

执行顺序（经典手写题）：

正常：@Around(前段) → @Before → 目标方法 → @Around(后段) → @After → @AfterReturning
异常：@Around(前段) → @Before → 目标方法抛异常 → @After → @AfterThrowing → @Around 内 catch


易错点：@After 在 @AfterReturning/@AfterThrowing 之前执行（它等价 finally），很多人记反。

环绕通知的独门能力 —— ProceedingJoinPoint.proceed()：

• 不调 → 拦截掉目标方法（限流、权限拒绝）

• 调一次 → 正常放行

• 调多次 → 重试（需幂等）

• 传参 proceed(args) → 篡改入参

• 夹在中间计时 → 精确测方法耗时

四、切点表达式 Pointcut

execution 最常用：

execution(* com.example.service..*(..))   // service 包及子包所有方法
execution(public * *(..))                  // 所有 public 方法
execution(* com..*.save*(..))              // 所有 save 开头的方法
// 语法：execution(修饰符? 返回值 包.类.方法(参数) 异常?)


其他指示符：

指示符 含义

@annotation(...) 匹配标注了指定注解的方法（日志切面用的）

within(...) 匹配某类/包下所有方法

args(...) 匹配参数类型符合的方法

bean(...) 匹配某个 Bean 名

this / target 按代理类型/目标类型匹配

可用 && || ! 组合。

@annotation vs execution：前者按注解精准匹配（需打标、侵入但精确），后者按表达式批量匹配（无侵入但范围大）。

五、底层实现：动态代理（面试核心）

Spring AOP 本质是动态代理，两套实现按条件自动选择：

JDK 动态代理 CGLIB 代理

前提 目标类实现接口 无要求

原理 实现接口 + 反射 继承目标类 + 字节码生成子类

限制 只能代理接口方法 不能代理 final 类/方法

默认 — ✅ Spring Boot 2.x 起默认全用 CGLIB

代理的完整生命周期：

【启动】
1. 扫描 @Service → new 真身实例
2. 发现有切面匹配该类方法
3. CGLIB 生成代理子类，把切面逻辑织进重写方法
4. 容器里放的是【代理】，不是真身

【运行】
5. @Autowired 取出的是代理
6. 调方法 → 代理(切面) → proceed → 真身 → 返回

六、@Transactional：AOP 的经典应用

结论：@Transactional 就是 Spring 内置的环绕切面，结构和自定义日志切面几乎一模一样：

阶段 @OperationLog 切面 @Transactional 切面

前置 记 startTime 拿连接、setAutoCommit(false)

proceed joinPoint.proceed() 内部调 proceed

后置 success=1、算耗时 commit

异常 success=0、记 error rollback

finally insert 日志 释放连接

区别：自定义切面是自己写 @Aspect + 自定义注解；@Transactional 是 Spring 内置 TransactionInterceptor + 官方注解，机制同宗同源。

- 其他：timeout（防长事务）、readOnly = true（只读优化）

七、六个失效坑（根源全是「没走代理」）

# 场景 原因 解法

*1 new 出来的对象 裸对象无代理 交给容器管理，@Autowired 取

2 同类内部调用 this.methodB() this 是真身，绕过代理 注入自己 / AopContext.currentProxy() / 拆到另一个 Bean

3 private 方法贴注解 JDK 接口没有它 / CGLIB 子类重写不了 只能标 public 方法

4 final 方法贴注解 CGLIB 靠继承重写，final 重写不了 去掉 final

5 异常被 try-catch 吞掉 代理看不到异常 → 走 commit，脏数据入库 catch 里 throw e 或手动 setRollbackOnly()

6 抛受检异常不回滚 默认只回滚运行时异常 @Transactional(rollbackFor = Exception.class)

自注入解法示例（坑 1/坑 2 通用）：
@Service
public class UserService {
@Autowired
@Lazy
private UserService self;   // 容器给的代理

    public void methodA() {
        self.methodB();   //  走代理，切面/事务生效
    }

    @Transactional
    public void methodB() { ... }
}


为什么不死循环：Spring 先实例化真身 → 代理工厂已持有引用 → 填充 self 时把现成代理塞进去。加 @Lazy 更稳（Spring Boot 2.6+ 默认禁循环依赖时尤其推荐）。

根治之道：把两个方法拆到不同 Bean，从设计上避免自调用，比玩代理花活更干净。

八、多切面执行顺序

• 用 @Order(n) 或实现 Ordered 接口，数字越小优先级越高

- 优先级高的切面 @Around 包得更外层（像洋葱，外层先进、后出）
  • 同 @Order 时顺序不确定，别依赖默认

Order(1) 切面  ← 最外层
Order(2) 切面
目标方法
Order(2) 结束
Order(1) 结束



十、面试速记卡（60 秒答完）


① 动机：横切关注点解耦，无侵入增强
② 公式：切面 = 切点 + 通知；织入目标 → 生成代理
③ 5 通知：Before / After / AfterReturning / AfterThrowing / Around(最强)
顺序：Around前 → Before → 方法 → Around后 → After → AfterReturning
④ 切点：execution(常用) / @annotation / within / args / bean
⑤ 底层：JDK代理(接口) vs CGLIB(继承, Boot默认)
⑥ 心法：@Autowired拿代理，this/new是真身 → 绕过代理就失效
⑦ 应用：@Transactional就是内置环绕切面；事务6大失效坑同源
⑧ 对比：Spring AOP(运行期,轻) ⊂ AspectJ(编译期,全)；@Order控多切面


面试官问「AOP 你了解多少」的答题节奏：

1. 动机（横切解耦）
2. 核心概念（切面 = 切点 + 通知）
3. 五种通知 + 执行顺序
4. 底层动态代理（JDK/CGLIB），抛「内部调用失效」坑
5. 举 @Transactional 收尾（结合自己做过的日志切面讲实例，加分）

附：完整示例代码

@Slf4j
@Aspect
@Component
@RequiredArgsConstructor
public class OperationLogAspect {

    private final OperationLogMapper operationLogMapper;
    private final JwtUtil jwtUtil;

    @Around("@annotation(operationLog)")
    public Object recordLog(ProceedingJoinPoint joinPoint,
                            OperationLog operationLog) throws Throwable {
        long startTime = System.currentTimeMillis();
        com.example.library.entity.OperationLog logEntity =
                new com.example.library.entity.OperationLog();
        logEntity.setOperation(operationLog.value());

        HttpServletRequest request = getRequest();
        if (request != null) {
            logEntity.setRequestMethod(request.getMethod());
            logEntity.setRequestUri(request.getRequestURI());
            logEntity.setIp(getClientIp(request));
            String token = request.getHeader("Authorization");
            if (token != null && token.startsWith("Bearer ")) {
                try {
                    logEntity.setUsername(jwtUtil.getUsername(token.substring(7)));
                    logEntity.setRole(jwtUtil.getRole(token.substring(7)));
                } catch (Exception e) {
                    log.warn("解析 token 失败，操作日志不记录用户信息");
                }
            }
        }

        try {
            Object result = joinPoint.proceed();   // 手动放行目标方法
            logEntity.setSuccess(1);
            if (result instanceof Result<?> r && r.getCode() != 200) {
                logEntity.setSuccess(0);
                logEntity.setStatusCode(r.getCode());
                logEntity.setErrorMessage(r.getMessage());
            }
            return result;
        } catch (Exception e) {
            logEntity.setSuccess(0);
            logEntity.setStatusCode(500);
            logEntity.setErrorMessage(e.getMessage());
            throw e;                                // 不吞异常
        } finally {
            logEntity.setCostTime(System.currentTimeMillis() - startTime);
            operationLogMapper.insert(logEntity);   // 无论成败都落库
        }
    }

    private HttpServletRequest getRequest() {
        ServletRequestAttributes attributes =
                (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
        return attributes == null ? null : attributes.getRequest();
    }

    private String getClientIp(HttpServletRequest request) {
        String ip = request.getHeader("X-Forwarded-For");
        if (ip != null && !ip.isBlank()) {
            return ip.split(",")[0];
        }
        return request.getRemoteAddr();
    }
}


可优化点：
• 同步写库会拖慢接口 → 改异步（@Async/线程池/MQ）
