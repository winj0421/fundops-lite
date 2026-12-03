package com.fundops.order.mapper;

import com.fundops.order.entity.FundOrder;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;

@Mapper
public interface OrderMapper {

    @Insert("""
        INSERT INTO fund_order (order_no, user_id, fund_id, amount, status, idempotency_key)
        VALUES (#{orderNo}, #{userId}, #{fundId}, #{amount}, #{status}, #{idempotencyKey})
        """)
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(FundOrder order);

    @Select("SELECT * FROM fund_order WHERE order_no = #{orderNo}")
    FundOrder selectByOrderNo(@Param("orderNo") String orderNo);

    @Select("SELECT * FROM fund_order WHERE user_id = #{userId} AND idempotency_key = #{idempotencyKey}")
    FundOrder selectByUserAndIdemKey(@Param("userId") Long userId, @Param("idempotencyKey") String idempotencyKey);

    // 当前读（加锁读），绕过 REPEATABLE READ 的一致性快照，能看到其他事务刚提交的订单
    @Select("SELECT * FROM fund_order WHERE user_id = #{userId} AND idempotency_key = #{idempotencyKey} FOR UPDATE")
    FundOrder selectByUserAndIdemKeyForUpdate(@Param("userId") Long userId, @Param("idempotencyKey") String idempotencyKey);

    @Select("SELECT * FROM fund_order WHERE user_id = #{userId} ORDER BY create_time DESC LIMIT #{size} OFFSET #{offset}")
    List<FundOrder> selectByUserId(@Param("userId") Long userId, @Param("offset") int offset, @Param("size") int size);

    @Select("SELECT COUNT(*) FROM fund_order WHERE user_id = #{userId}")
    long countByUserId(@Param("userId") Long userId);

    // 管理员视图：全部用户订单
    @Select("SELECT * FROM fund_order ORDER BY create_time DESC, id DESC LIMIT #{size} OFFSET #{offset}")
    List<FundOrder> selectAll(@Param("offset") int offset, @Param("size") int size);

    @Select("SELECT COUNT(*) FROM fund_order")
    long countAll();

    @Update("UPDATE fund_order SET status = #{status} WHERE order_no = #{orderNo} AND status = #{expectedStatus}")
    int updateStatus(@Param("orderNo") String orderNo, @Param("expectedStatus") String expectedStatus, @Param("status") String status);

    // 找出长时间停留在 PENDING 的订单（update_time 超过指定分钟数未变化）
    @Select("""
        SELECT * FROM fund_order
        WHERE status = 'PENDING'
          AND update_time < DATE_SUB(NOW(), INTERVAL #{minutes} MINUTE)
        ORDER BY update_time
        LIMIT #{limit}
        """)
    List<FundOrder> selectStalePendingOrders(@Param("minutes") int minutes, @Param("limit") int limit);

    // 补偿重发次数 +1（同时会刷新 update_time，下一轮扫描至少间隔指定分钟数）
    @Update("UPDATE fund_order SET compensate_count = compensate_count + 1 WHERE order_no = #{orderNo}")
    int incrementCompensateCount(@Param("orderNo") String orderNo);

    // 补偿次数耗尽仍为 PENDING，置为 FAILED（乐观条件：仅 PENDING 可变更）
    @Update("UPDATE fund_order SET status = 'FAILED' WHERE order_no = #{orderNo} AND status = 'PENDING'")
    int markFailedIfPending(@Param("orderNo") String orderNo);
}
