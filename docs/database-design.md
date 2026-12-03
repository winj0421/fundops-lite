# 数据库设计文档

## 1. 数据库基本信息

- 数据库名称：fundops
- 数据库类型：MySQL
- 字符集：utf8mb4

## 2. fund_info 基金信息表

### 2.1 表用途

存储基金基本信息，包括基金代码、名称、类型、净值和状态等。

### 2.2 字段设计

| 字段名 | 数据类型 | 是否允许为空 | 默认值 | 说明 |
|---|---|---|---|---|
| id | BIGINT UNSIGNED | 否 | 自增 | 基金主键ID |
| fund_code | VARCHAR(20) | 否 | 无 | 基金代码 |
| fund_name | VARCHAR(100) | 否 | 无 | 基金名称 |
| fund_type | VARCHAR(30) | 否 | 无 | 基金类型 |
| nav | DECIMAL(10,4) | 否 | 无 | 基金单位净值 |
| status | TINYINT | 否 | 1 | 基金状态 |
| create_time | DATETIME | 否 | CURRENT_TIMESTAMP | 创建时间 |
| update_time | DATETIME | 否 | CURRENT_TIMESTAMP | 更新时间 |

### 2.3 索引设计

| 索引名称 | 索引类型 | 索引字段 | 说明 |
|---|---|---|---|
| PRIMARY | 主键索引 | id | 主键 |
| uk_fund_code | 唯一索引 | fund_code | 保证基金代码唯一 |
| idx_fund_type | 普通索引 | fund_type | 基金类型筛选 |
| idx_type_status | 联合索引 | fund_type, status | 基金类型与状态组合筛选 |

## 3. user_info 用户信息表

### 3.1 表用途

存储系统用户的基本信息，包括用户名、真实姓名、用户状态和联系方式等。

### 3.2 字段设计

| 字段名 | 数据类型 | 是否允许为空 | 默认值 | 说明 |
|---|---|---|---|---|
| id | BIGINT UNSIGNED | 否 | 自增 | 数据库主键 |
| username | VARCHAR(50) | 否 | 无 | 用户名，字符集 ascii、排序规则 ascii_bin（区分大小写） |
| password | VARCHAR(100) | 是 | NULL | BCrypt 密码哈希 |
| real_name | VARCHAR(50) | 否 | 无 | 用户真实姓名 |
| role | VARCHAR(20) | 否 | USER | 角色：ADMIN-管理员，USER-普通用户 |
| status | TINYINT | 否 | 1 | 状态：0-停用，1-正常 |
| create_time | DATETIME | 否 | CURRENT_TIMESTAMP | 创建时间 |
| phone | VARCHAR(20) | 否 | 无 | 手机号 |

### 3.3 索引设计

| 索引名称 | 索引类型 | 索引字段 | 说明 |
|---|---|---|---|
| PRIMARY | 主键索引 | id | 主键 |
| uk_phone | 唯一索引 | phone | 保证手机号唯一 |

### 3.4 约束与表选项

- CHECK 约束 `chk_user_status`：`status IN (0, 1)`
- 存储引擎：InnoDB
- 字符集：utf8mb4，排序规则：utf8mb4_0900_ai_ci
- 表注释：用户信息表
- `username` 列独立使用 `ascii` 字符集与 `ascii_bin` 排序规则，按字节比较，查询区分大小写

## 4. fund_order 申购订单表

### 4.1 表用途

存储用户基金申购订单，包括订单编号、用户、基金、金额、状态和幂等键等。

### 4.2 字段设计

| 字段名 | 数据类型 | 是否允许为空 | 默认值 | 说明 |
|---|---|---|---|---|
| id | BIGINT UNSIGNED | 否 | 自增 | 数据库主键 |
| order_no | VARCHAR(32) | 否 | 无 | 业务订单号（时间戳+随机数） |
| user_id | BIGINT UNSIGNED | 否 | 无 | 用户ID，外键关联 user_info |
| fund_id | BIGINT UNSIGNED | 否 | 无 | 基金ID，外键关联 fund_info |
| amount | DECIMAL(12,2) | 否 | 无 | 申购金额 |
| status | VARCHAR(16) | 否 | PENDING | 订单状态：PENDING/PROCESSING/SUCCESS/FAILED/CANCELLED |
| compensate_count | INT | 否 | 0 | 补偿任务重发消息的次数，达到 3 次仍为 PENDING 则置为 FAILED |
| idempotency_key | VARCHAR(64) | 否 | 无 | 幂等键，客户端生成 |
| create_time | DATETIME | 否 | CURRENT_TIMESTAMP | 创建时间 |
| update_time | DATETIME | 否 | CURRENT_TIMESTAMP | 更新时间（自动更新） |

### 4.3 索引设计

| 索引名称 | 索引类型 | 索引字段 | 说明 |
|---|---|---|---|
| PRIMARY | 主键索引 | id | 主键 |
| uk_order_no | 唯一索引 | order_no | 订单号全局唯一 |
| uk_user_idem | 唯一索引 | user_id, idempotency_key | 同一用户同一幂等键只允许一个订单 |
| idx_fo_user_id | 普通索引 | user_id | 按用户查询订单 |
| idx_fo_fund_id | 普通索引 | fund_id | 按基金查询订单 |
| idx_fo_status | 普通索引 | status | 按状态筛选订单 |

### 4.4 约束与表选项

- 外键 `fk_fo_user`：user_id → user_info(id)
- 外键 `fk_fo_fund`：fund_id → fund_info(id)
- CHECK `chk_fo_status`：status IN ('PENDING','PROCESSING','SUCCESS','FAILED','CANCELLED')
- CHECK `chk_fo_amount`：amount > 0
- 存储引擎：InnoDB
- 字符集：utf8mb4，排序规则：utf8mb4_0900_ai_ci

### 4.5 设计要点

- **幂等控制**：通过 `(user_id, idempotency_key)` 唯一约束防止同一用户重复提交相同订单，数据库层面兜底
- **金额精度**：使用 DECIMAL(12,2) 而非 FLOAT/DOUBLE，避免浮点精度丢失
- **状态机**：PENDING → PROCESSING → SUCCESS/FAILED，CANCELLED 可从 PENDING 进入，终态不可逆
- **订单号生成**：时间戳（yyyyMMddHHmmss）+ 6位随机数，保证可读性和唯一性
- **订单补偿**：`compensate_count` 记录定时任务重新投递事件的次数，配合 `update_time` 控制补偿间隔

## 5. order_event_dead_letter 订单事件死信表

### 5.1 表用途

存储重试耗尽后仍处理失败的订单事件，供人工排查或后续补偿处理。

### 5.2 字段设计

| 字段名 | 数据类型 | 是否允许为空 | 默认值 | 说明 |
|---|---|---|---|---|
| id | BIGINT UNSIGNED | 否 | 自增 | 主键 |
| order_no | VARCHAR(32) | 否 | 无 | 业务订单号 |
| user_id | BIGINT UNSIGNED | 否 | 无 | 用户ID |
| fund_id | BIGINT UNSIGNED | 否 | 无 | 基金ID |
| amount | DECIMAL(12,2) | 否 | 无 | 申购金额 |
| retry_count | INT | 否 | 0 | 进入死信前的重试次数 |
| error_message | VARCHAR(255) | 是 | NULL | 失败原因 |
| status | VARCHAR(16) | 否 | UNHANDLED | 处理状态：UNHANDLED/HANDLED |
| create_time | DATETIME | 否 | CURRENT_TIMESTAMP | 创建时间 |
| update_time | DATETIME | 否 | CURRENT_TIMESTAMP | 更新时间（自动更新） |

### 5.3 索引设计

| 索引名称 | 索引类型 | 索引字段 | 说明 |
|---|---|---|---|
| PRIMARY | 主键索引 | id | 主键 |
| idx_dlq_order_no | 普通索引 | order_no | 按订单号排查 |
| idx_dlq_status | 普通索引 | status | 按处理状态筛选 |

### 5.4 设计要点

- 死信消息由 `OrderDlqConsumer` 写入，落库失败时仅记录日志并 ACK，避免消息反复投递
- `status` 默认 `UNHANDLED`，预留人工处理标记为 `HANDLED` 的能力
- 落库表不设外键，避免死信订单对应的用户/基金被清理后无法写入