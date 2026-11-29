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

## 3. fund_order 申购订单表

待实现