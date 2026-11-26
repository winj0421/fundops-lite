package com.fundops.controller;

import com.fundops.entity.FundInfo;
import com.fundops.common.Result;
import com.fundops.service.FundService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.List;

@RestController
@RequestMapping("/api/funds")
public class FundController {

    private final FundService fundService;

    public FundController(FundService fundService) {
        this.fundService = fundService;
    }

    @GetMapping
    public Result<List<FundInfo>> getAllFunds() {
        return Result.success(fundService.getAllFunds());
    }

    @GetMapping("/{id}")
    public Result<FundInfo> getFundById(@PathVariable Long id) {
        return Result.success(fundService.getFundById(id));
    }

    @GetMapping("/type")
    public Result<List<FundInfo>> getFundByType(@RequestParam("type") String type) {
        return Result.success(fundService.getFundsByType(type));
    }
}