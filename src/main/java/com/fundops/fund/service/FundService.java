package com.fundops.fund.service;

import java.util.List;
import com.fundops.fund.entity.FundInfo;
import com.fundops.fund.mapper.FundMapper;
import org.springframework.stereotype.Service;
import com.fundops.common.PageResult;
import com.fundops.common.NotFoundException;

@Service
public class FundService {

    private final FundMapper fundMapper;

    public FundService(FundMapper fundMapper) {
        this.fundMapper = fundMapper;
    }

    public List<FundInfo> getAllFunds() {
        return fundMapper.selectAll();
    }

    public FundInfo getFundById(Long id) {
        FundInfo fund = fundMapper.selectById(id);

        if (fund == null) {
            throw new NotFoundException("基金不存在");
        }

        return fund;
    }

    public List<FundInfo> getFundsByType(String fundType)
    {
        return fundMapper.selectByType(fundType);
    }

    /*
    public List<FundInfo> getFundsByPage(int page, int size) {
        int offset = (page - 1) * size;
        return fundMapper.selectPage(offset, size);
    }
    */

    public PageResult<FundInfo> getFundsByPage(int page, int size) {
        int offset = (page - 1) * size;
        List<FundInfo> records = fundMapper.selectPage(offset, size);
        long total = fundMapper.countAll();
        int totalPages = (int) ((total + size - 1) / size);

        // 封装分页结果
        return new PageResult<>(
                page,
                size,
                total,
                totalPages,
                records
        );
    }

    public long countAllFunds() {
        return fundMapper.countAll();
    }
}
