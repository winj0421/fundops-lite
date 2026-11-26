package com.fundops.service;

import com.fundops.entity.FundInfo;
import com.fundops.mapper.FundMapper;
import org.springframework.stereotype.Service;

import java.util.List;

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
            throw new RuntimeException("基金不存在");
        }

        return fund;
    }

    public List<FundInfo> getFundsByType(String fundType) {
        return fundMapper.selectByType(fundType);
    }
}