package com.fundops.mapper;

import com.fundops.entity.FundInfo;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface FundMapper {

    @Select("""
            SELECT
                id,
                fund_code AS fundCode,
                fund_name AS fundName,
                fund_type AS fundType,
                nav
            FROM fund_info
            """)
    List<FundInfo> selectAll();

    @Select("""
            SELECT
                id,
                fund_code AS fundCode,
                fund_name AS fundName,
                fund_type AS fundType,
                nav
            FROM fund_info
            WHERE id = #{id}
            """)
    FundInfo selectById(Long id);

    @Select("""
        SELECT
            id,
            fund_code AS fundCode,
            fund_name AS fundName,
            fund_type AS fundType,
            nav
        FROM fund_info
        WHERE fund_type = #{fundType}
        """)
    List<FundInfo> selectByType(String fundType);
}