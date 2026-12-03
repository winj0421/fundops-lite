package com.fundops.order.controller;

import com.fundops.common.PageResult;
import com.fundops.common.Result;
import com.fundops.order.dto.CreateOrderRequest;
import com.fundops.order.dto.OrderResponse;
import com.fundops.order.entity.FundOrder;
import com.fundops.order.service.OrderService;
import com.fundops.user.entity.UserInfo;
import com.fundops.user.mapper.UserMapper;
import jakarta.validation.Valid;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

// 订单接口
@RestController
@RequestMapping("/api/orders")
public class OrderController {

    private final OrderService orderService;
    private final UserMapper userMapper;

    public OrderController(OrderService orderService, UserMapper userMapper) {
        this.orderService = orderService;
        this.userMapper = userMapper;
    }

    // 创建申购订单
    @PostMapping
    public Result<OrderResponse> createOrder(@Valid @RequestBody CreateOrderRequest request) {
        UserInfo currentUser = getCurrentUser();
        FundOrder order = orderService.createOrder(
                currentUser.getId(), request.getFundId(), request.getAmount(), request.getIdempotencyKey());
        return Result.success(orderService.toResponse(order));
    }

    // 查询订单详情（带归属校验）
    @GetMapping("/{orderNo}")
    public Result<OrderResponse> getOrder(@PathVariable String orderNo) {
        UserInfo currentUser = getCurrentUser();
        boolean isAdmin = "ADMIN".equals(currentUser.getRole());
        FundOrder order = orderService.getOrderByNo(orderNo, currentUser.getId(), isAdmin);
        return Result.success(orderService.toResponse(order));
    }

    // 分页查询订单：USER 仅本人；ADMIN 可查看全部用户
    @GetMapping
    public Result<PageResult<OrderResponse>> getMyOrders(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int size) {
        if (page < 1 || size < 1 || size > 100) {
            throw new IllegalArgumentException("分页参数不合法");
        }
        UserInfo currentUser = getCurrentUser();
        boolean isAdmin = "ADMIN".equals(currentUser.getRole());
        PageResult<FundOrder> orders = isAdmin
                ? orderService.getAllOrders(page, size)
                : orderService.getOrdersByUser(currentUser.getId(), page, size);
        return Result.success(orderService.toResponsePage(orders));
    }

    // 从 SecurityContext 获取当前用户完整信息
    private UserInfo getCurrentUser() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        String username = auth.getName();
        UserInfo user = userMapper.selectByUsernameForAuth(username);
        if (user == null) {
            throw new IllegalStateException("当前用户不存在");
        }
        return user;
    }
}
