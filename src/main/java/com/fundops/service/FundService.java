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
        return fundMapper.selectById(id);
    }
}