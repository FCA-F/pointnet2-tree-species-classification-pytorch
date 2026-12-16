一、MQ 是什么
MQ = Message Queue（消息队列），是一类技术品类的统称，不是某个产品。
具体产品：RabbitMQ（我们在用）、Kafka、RocketMQ、ActiveMQ、Pulsar。
RabbitMQ 遵循 AMQP 协议；Spring 用 Spring AMQP封装（RabbitTemplate、@RabbitListener）。
RabbitMQ ≠ Kafka：RabbitMQ 是"快递柜"（取走即删）；Kafka 是"可回放的录像"（日志留存、offset 可倒带、消费组多订阅、百万级吞吐）。
二、MQ 的四大意义（上不上 MQ，就看图哪条）

意义	        作用	                        典型场景
① 削峰填谷	队列兜住瞬时洪峰，匀速放给下游	秒杀、大促
② 异步	耗时活从主流程摘出，发完消息就返回	日志、发邮件
③ 解耦	生产方不关心谁消费、消费方挂没挂	业务/审计分离
④ 广播	一份事件多下游各消费各的	入库+风控+数仓

⚠️ 削峰是"缓冲/承接"，不是"消灭"高并发；持续洪流削不了，得靠扩容 Consumer 或限流。

三、核心概念与模型

Producer(生产者) → Exchange(交换机) → Queue(队列) → Consumer（消费者）

Exchange 只管路由，不存消息；Queue 是缓冲池，真正存消息（削峰功臣）。
四种交换机：direct（精确路由键，最常用）、topic（通配符）、fanout（广播）、headers。
Virtual Host：MQ 内的逻辑隔离单元（≈库的 namespace），默认 /。
Binding：交换机↔队列的绑定关系 + routing key。
队列关键字段：Ready（排队等消费）/ Unacked（已投递等 ACK）/ Total（=Ready+Unacked）。
四、可靠性机制（MQ 最硬核的一块）
1. ACK / NACK —— 消费端回执（消息不丢的基石）
   ACK：处理成功，MQ 删消息（签收）。
   NACK：处理失败（拒收），requeue=true 回队列重投 / requeue=false 进死信或丢弃。
   三种模式：
   none：一出队列就算成功，最快最不可靠；
   auto（推荐）：Spring 看方法抛不抛异常自动 ACK/NACK；
   manual：代码里手写 channel.basicAck/Nack，最灵活。
2. 死信队列（DLX）—— 失败消息的隔离区
   触发三种死信：① NACK + requeue=false；② 消息 TTL 过期；③ 队列长度超限。
   主队列配 .deadLetterExchange() + .deadLetterRoutingKey()，必须补齐全套：死信交换机 + 死信队列 + 绑定，否则死信无处可去照样丢。
   死信是"隔离区"不是终点，要配死信 Consumer / 告警 / 重放，防堆积。
3. retry —— 内存重试
   yaml
   retry:
   enabled: true
   max-retries: 2          # 首次+2次=共3次
   initial-interval: 1s
   multiplier: 2           # 指数退避 1s→2s
   max-interval: 5s
   default-requeue-rejected: false   # 失败不回主队列刷屏，踢进死信

⚠️ retry 是内存重试，应用重启会丢这条；前提是 Consumer 别 try-catch 吞异常。

4. Confirm / Return —— 生产端回执（和 ACK 镜像）
   publisher-confirm-type: correlated：异步 + 带 messageId 回调，MQ 确认收到才回执。
   ⚠️ ack=true 只代表到交换机，不代表进队列！路由键错/没绑定会被静默丢弃但 ack 仍 true。
   补 publisher-returns: true + template.mandatory: true + ReturnsCallback，兜住"到交换机却进不了队列"。
   发消息要带 CorrelationData(messageId)，否则回调里 data=null，ID 断链。
5. 幂等（不重）—— messageId + 唯一索引
   MQ 是 at-least-once，必重复（ACK 前宕机 / 网络抖 / retry / 生产者重发）。
   UUID 在【生产者】生成，全程不变，是"同一条消息"的身份证据。
   消费前查账（Redis/DB）+ UNIQUE KEY(message_id) 数据库兜底（最硬防线）。
   Consumer 接住 DuplicateKeyException 当成功 ACK，别进死信。
   五、Outbox / 本地消息表（Transactional Outbox）

解决双写一致性：业务库 + 发 MQ 是两个系统、无共享事务，会出现"业务 commit 成功、消息发送失败"的静默丢失缝隙。

核心思想：把"待发消息"和"业务数据"塞进同一个本地事务，一次 commit，双写变单写。

纯文本
BEGIN;
INSERT biz_table(...);      -- 业务事实
INSERT mq_message(...);     -- 待发消息(Outbox)
COMMIT;                        -- 原子：同生共死，缝隙消失
mq_message 字段：message_id(重试保原号供去重)、payload(原文)、status(0待发/1成功/2停重试)、retry_count、next_retry_time、last_error。
定时扫 status=0 AND next_retry_time<=now 重发，Confirm+Return 双确认才置 status=1；超上限置 2 + 告警。
status=1 ≠ 消费成功，只代表"生产端已送达 MQ 且未退回"，消费入库靠消费端 ACK + 幂等。
多实例要加 PROCESSING 抢占状态（UPDATE...WHERE status=0）+ FOR UPDATE SKIP LOCKED。
成功记录要归档/TTL，防表膨胀。

Outbox 只保证 at-least-once，"不重"必须靠消费端幂等兜底。

六、一致性的本质（CAP / BASE 入门）
强一致（@Transactional 直接写）	最终一致（MQ 异步）
保证	零窗口，写完立即可读	有窗口，会自愈
代价	耦合 + 拖慢主流程 + 一起挂	短暂不一致窗口
适用	读己之写、实时账务/库存	日志、通知、埋点、异步对账


MQ 只引入"短暂可自愈窗口"；"永久丢失"是可靠性没做全的 bug，不是 MQ 原罪。
没有免费午餐：强一致用"耦合/可用性"付账，最终一致用"窗口期"付账。
企业级混合架构：核心数据走强一致，旁路/日志/通知走最终一致。
七、⚠️ 选型判据（最重要，钉死）

判据不是"改几个表"，而是"一个 @Transactional 罩不罩得住？"

同库（几张表都行） → 一个 @Transactional 直接写，不要 Outbox、不要 MQ。本地事务免费、原子、强一致。
跨边界（跨服务/跨库/跨进程）​ → 事务里落消息表（Outbox）保"消息必在"，MQ 运出边界，下游最终一致。
再叠加"图 MQ 哪条意义"：有真实峰值→削峰；有重活→异步；要跨系统独立演进→解耦；一份事件多下游→广播。四条都不沾 → 别上 MQ。

图书馆单体审计日志：同库、单消费者、量小 → 业务事务里直接 insert operation_log，零冗余天然不丢，MQ+Outbox 属过度设计（存档备用，等微服务拆分再启用）。

八、一页速查（背这个）
纯文本
要不要 MQ？ → 事务罩得住吗？
罩得住(同库) → @Transactional 直接写，完事
罩不住(跨服务) → Outbox 落消息表 + MQ + 下游最终一致

用 MQ 要配齐(不丢不重有兜底)：
生产端: publisher-confirm(correlated) + returns + mandatory + 消息持久化
MQ端  : 队列/交换机 durable + 死信三件套
消费端: auto ACK + retry(指数退避) + 死信Consumer + messageId幂等(唯一索引兜底)
Outbox: 同事务落 mq_message + 定时重试 + 双确认才标成功 + 归档

三个"只"记住：
Confirm ack=true 只到交换机，不到队列
status=1 只到 MQ，不到消费入库
UUID 只发身份证，判重靠唯一索引