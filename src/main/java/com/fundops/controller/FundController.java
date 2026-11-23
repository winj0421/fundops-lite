package com.fundops.controller;

import com.fundops.entity.FundInfo;
import com.fundops.service.FundService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.PathVariable;

import java.util.List;

@RestController
@RequestMapping("/api/funds")
public class FundController {

    private final FundService fundService;

    public FundController(FundService fundService) {
        this.fundService = fundService;
    }

    @GetMapping
    public List<FundInfo> getAllFunds() {
        return fundService.getAllFunds();
    }

    @GetMapping("/{id}")
    public FundInfo getFundById(@PathVariable Long id) {
        return fundService.getFundById(id);
    }
}