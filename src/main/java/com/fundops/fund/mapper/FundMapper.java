package com.fundops.fund.mapper;

import com.fundops.fund.entity.FundInfo;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface FundMapper {

    @Select("SELECT * FROM fund_info")
    List<FundInfo> selectAll();

    @Select("SELECT * FROM fund_info WHERE id = #{id}")
    FundInfo selectById(Long id);

    @Select("SELECT * FROM fund_info WHERE fund_type = #{fundType}")
    List<FundInfo> selectByType(String fundType);

    @Select("SELECT * FROM fund_info ORDER BY id LIMIT #{size} OFFSET #{offset}")
    List<FundInfo> selectPage(
            @Param("offset") int offset,
            @Param("size") int size
    );

    @Select("SELECT COUNT(*) FROM fund_info")
    long countAll();
}
