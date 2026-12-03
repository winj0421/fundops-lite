package com.fundops.order.mapper;

import com.fundops.order.entity.OrderEventDeadLetter;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;

@Mapper
public interface OrderEventDeadLetterMapper {

    @Insert("""
        INSERT INTO order_event_dead_letter
            (order_no, user_id, fund_id, amount, retry_count, error_message, status)
        VALUES
            (#{orderNo}, #{userId}, #{fundId}, #{amount}, #{retryCount}, #{errorMessage}, #{status})
        """)
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(OrderEventDeadLetter record);
}
