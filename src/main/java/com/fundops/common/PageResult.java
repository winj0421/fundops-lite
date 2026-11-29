package com.fundops.common;

import java.util.List;

//封装分页信息和数据
public class PageResult<T> {

    private int page;
    private int size;
    private long total;
    private int totalPages;
    private List<T> records;

    public PageResult() {
    }

    public PageResult(int page, int size, long total,
                      int totalPages, List<T> records) {
        this.page = page;
        this.size = size;
        this.total = total;
        this.totalPages = totalPages;
        this.records = records;
    }

    public int getPage() {
        return page;
    }

    public void setPage(int page) {
        this.page = page;
    }

    public int getSize() {
        return size;
    }

    public void setSize(int size) {
        this.size = size;
    }

    public long getTotal() {
        return total;
    }

    public void setTotal(long total) {
        this.total = total;
    }

    public int getTotalPages() {
        return totalPages;
    }

    public void setTotalPages(int totalPages) {
        this.totalPages = totalPages;
    }

    public List<T> getRecords() {
        return records;
    }

    public void setRecords(List<T> records) {
        this.records = records;
    }
}