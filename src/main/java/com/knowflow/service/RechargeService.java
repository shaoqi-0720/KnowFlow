package com.knowflow.service;

import com.knowflow.exception.CustomException;
import com.knowflow.model.RechargeOrder;
import com.knowflow.model.RechargeOrder.OrderStatus;
import com.knowflow.model.RechargePackage;
import com.knowflow.repository.RechargeOrderRepository;
import com.knowflow.repository.RechargePackageRepository;
import com.knowflow.utils.PriceUtil;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Random;






@Slf4j
@Service
@RequiredArgsConstructor
public class RechargeService {

    private final WxPayService wxPayService;
    private final RechargePackageRepository packageRepository;
    private final RechargeOrderRepository orderRepository;
    private final UserTokenService userTokenService;

    


    public List<RechargePackage> getAllPackages() {
        return packageRepository.findAllByEnabledTrueAndDeletedFalseAndPackagePriceGreaterThanOrderBySortOrderAsc(1L);
    }

    


    public RechargePackage getPackageById(Integer id) {
        return packageRepository.findById(id)
                .orElseThrow(() -> new CustomException("套餐不存在", HttpStatus.BAD_REQUEST));
    }

    







    @Transactional(rollbackFor = Exception.class)
    public WxPayService.PrePayInfoResBo createRechargeOrder(
            String userId,
            Integer packageId,
            Long customAmount) {

        
        RechargePackage rechargePackage = null;
        Long amount;
        Long llmToken;
        Long embeddingToken;
        String description;

        if (packageId != null && packageId > 0) {
            
            rechargePackage = getPackageById(packageId);
            amount = rechargePackage.getPackagePrice();
            llmToken = rechargePackage.getLlmToken();
            embeddingToken = rechargePackage.getEmbeddingToken();
            description = "【KnowFlow】充值套餐：" + rechargePackage.getPackageName();
        } else {
            
            if (customAmount == null || customAmount <= 0) {
                throw new CustomException("充值金额无效", HttpStatus.BAD_REQUEST);
            }
            amount = customAmount;
            rechargePackage = packageRepository.findByPackagePriceAndEnabledIsTrueAndDeletedFalse(1)
                    .orElseThrow(() -> new CustomException("套餐不存在", HttpStatus.BAD_REQUEST));
            
            llmToken = amount * rechargePackage.getLlmToken();
            embeddingToken = amount * rechargePackage.getEmbeddingToken();
            description = "【KnowFlow】自定义充值￥" + PriceUtil.toYuanPrice(amount) + "元";
        }

        
        String tradeNo = generateTradeNo(userId);

        
        RechargeOrder order = new RechargeOrder();
        order.setTradeNo(tradeNo);
        order.setUserId(userId);
        order.setPackageId(packageId != null ? packageId : 0); 
        order.setAmount(amount);
        order.setLlmToken(llmToken);
        order.setEmbeddingToken(embeddingToken);
        order.setStatus(OrderStatus.NOT_PAY);
        order.setDescription(description);
        order.setWxTransactionId("");

        order = orderRepository.save(order);
        log.info("创建充值订单成功，order={}", order);

        
        WxPayService.PayOrderReq payReq = new WxPayService.PayOrderReq(tradeNo, description, amount.intValue());
        return wxPayService.createOrder(payReq);
    }

    


    @Transactional(rollbackFor = Exception.class)
    public void handlePayCallback(HttpServletRequest request) {
        
        WxPayService.PayCallbackBo callbackBo = wxPayService.payCallback(request);

        
        String tradeNo = callbackBo.outTradeNo();
        RechargeOrder order = orderRepository.findByTradeNo(tradeNo)
                .orElseThrow(() -> new CustomException("订单不存在", HttpStatus.BAD_REQUEST));

        
        if (callbackBo.payStatus() == WxPayService.RechargeStatusEnum.SUCCEED) {
            order.setStatus(OrderStatus.SUCCEED);
            order.setWxTransactionId(callbackBo.thirdTransactionId());
            order.setPayTime(java.time.LocalDateTime.ofEpochSecond(
                    callbackBo.successTime() / 1000, 0, java.time.ZoneOffset.of("+8")));
            log.info("充值订单支付成功，tradeNo={}, wxTransactionId={}", tradeNo, callbackBo.thirdTransactionId());
        } else if (callbackBo.payStatus() == WxPayService.RechargeStatusEnum.FAIL) {
            order.setStatus(OrderStatus.FAIL);
            log.warn("充值订单支付失败，tradeNo={}", tradeNo);
        } else {
            order.setStatus(OrderStatus.PAYING);
            log.info("充值订单支付中，tradeNo={}", tradeNo);
        }

        orderRepository.save(order);
        
        if (callbackBo.payStatus() == WxPayService.RechargeStatusEnum.SUCCEED) {
            this.paySuccessCallback(order);
        }
    }

    


    public List<RechargeOrder> getUserOrders(String userId, OrderStatus status) {
        if (status != null) {
            return orderRepository.findByUserIdAndStatusOrderByCreatedAtDesc(userId, status);
        }
        return orderRepository.findByUserIdOrderByCreatedAtDesc(userId);
    }

    


    public RechargeOrder getOrderDetail(String tradeNo) {
        return orderRepository.findByTradeNo(tradeNo)
                .orElseThrow(() -> new CustomException("订单不存在", HttpStatus.BAD_REQUEST));
    }

    @Transactional(rollbackFor = Exception.class)
    public RechargeOrder checkOrderPayStatus(String tradeNo) {
        
        WxPayService.PayCallbackBo bo = wxPayService.queryOrder(tradeNo);
        if (bo.payStatus() == WxPayService.RechargeStatusEnum.SUCCEED) {
            RechargeOrder order = orderRepository.findByTradeNo(tradeNo)
                    .orElseThrow(() -> new CustomException("订单不存在", HttpStatus.BAD_REQUEST));
            order.setStatus(OrderStatus.SUCCEED);
            order.setWxTransactionId(bo.thirdTransactionId());
            order.setPayTime(java.time.LocalDateTime.ofEpochSecond(
                    bo.successTime() / 1000, 0, java.time.ZoneOffset.of("+8")));
            order.setUpdatedAt(java.time.LocalDateTime.now());
            orderRepository.save(order);
            paySuccessCallback(order);
            return order;
        }

        return getOrderDetail(tradeNo);
    }


    


    private void paySuccessCallback(RechargeOrder rechargeOrder) {
        
        userTokenService.addLlmTokens(rechargeOrder.getUserId(), rechargeOrder.getLlmToken());
        userTokenService.addEmbeddingTokens(rechargeOrder.getUserId(), rechargeOrder.getEmbeddingToken());
    }

    



    private String generateTradeNo(String userId) {
        
        String date = java.time.LocalDate.now().format(java.time.format.DateTimeFormatter.ofPattern("yyyyMMdd"));
        String time = java.time.LocalTime.now().format(java.time.format.DateTimeFormatter.ofPattern("HHmmss"));
        String u = String.format("%06d", Long.parseLong(userId)).substring(0, 6);
        String random = String.format("%04d", new Random().nextInt(10000));
        String tradeNo = "R" + date + time + u + random;
        return tradeNo;
    }
}
