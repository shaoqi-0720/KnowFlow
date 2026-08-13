package com.knowflow.service;

import com.wechat.pay.java.core.Config;
import com.wechat.pay.java.core.RSAAutoCertificateConfig;
import com.wechat.pay.java.core.exception.ValidationException;
import com.wechat.pay.java.core.notification.NotificationConfig;
import com.wechat.pay.java.core.notification.NotificationParser;
import com.wechat.pay.java.core.notification.RequestParam;
import com.wechat.pay.java.service.payments.model.Transaction;
import com.wechat.pay.java.service.payments.nativepay.NativePayService;
import com.wechat.pay.java.service.payments.nativepay.model.Amount;
import com.wechat.pay.java.service.payments.nativepay.model.PrepayRequest;
import com.wechat.pay.java.service.payments.nativepay.model.PrepayResponse;
import com.wechat.pay.java.service.payments.nativepay.model.QueryOrderByOutTradeNoRequest;
import com.wechat.pay.java.service.payments.nativepay.model.SceneInfo;
import com.wechat.pay.java.service.refund.model.RefundNotification;
import com.knowflow.config.WxPayConfig;
import com.knowflow.utils.HttpRequestUtil;
import com.knowflow.utils.JsonUtil;
import jakarta.servlet.http.HttpServletRequest;
import lombok.Data;
import lombok.Getter;
import lombok.experimental.Accessors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.function.Function;






@Slf4j
@Service
public class WxPayService {

    
    private final static int PAY_EXPIRE_TIME = 100 * 60 * 1000;

    
    public static final DateTimeFormatter WX_PAY_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss'+08:00'");
    private final WxPayConfig wxPayConfig;

    private final NativePayService nativePayService;


    public WxPayService(WxPayConfig wxPayConfig) {
        this.wxPayConfig = wxPayConfig;
        if (wxPayConfig.isEnable()) {
            Config config = new RSAAutoCertificateConfig.Builder()
                    .merchantId(wxPayConfig.getMerchantId())
                    .privateKey(wxPayConfig.getPrivateKeyContent())
                    .merchantSerialNumber(wxPayConfig.getMerchantSerialNumber())
                    .apiV3Key(wxPayConfig.getApiV3Key())
                    .build();
            nativePayService = new NativePayService.Builder().config(config).build();
        } else {
            nativePayService = null;
        }
    }


    





    public PrePayInfoResBo createOrder(PayOrderReq payReq) {
        log.info("微信支付 >>>>>>>>>>>>>>>>> 请求：{}", JsonUtil.toStr(payReq));
        
        String prePayId = createPayOrder(payReq);
        return buildPayInfo(payReq, prePayId);
    }

    




    private String createPayOrder(PayOrderReq payReq) {
        PrepayRequest request = new PrepayRequest();
        request.setAppid(wxPayConfig.getAppId());
        request.setMchid(wxPayConfig.getMerchantId());
        request.setDescription(payReq.description());
        request.setNotifyUrl(wxPayConfig.getPayNotifyUrl());
        request.setOutTradeNo(payReq.tradeNo());

        Amount amount = new Amount();
        amount.setTotal(payReq.amount());
        amount.setCurrency("CNY");
        request.setAmount(amount);

        SceneInfo sceneInfo = new SceneInfo();
        sceneInfo.setPayerClientIp(HttpRequestUtil.getClientIp());
        request.setSceneInfo(sceneInfo);

        log.info("微信native下单, 微信请求参数: {}", JsonUtil.toStr(request));
        if (nativePayService == null) {
            throw new ValidationException("微信支付未启用");
        }
        PrepayResponse response = nativePayService.prepay(request);
        log.info("微信支付 >>>>>>>>>>>> 返回: {}", response.getCodeUrl());
        return response.getCodeUrl();
    }

    





    private PrePayInfoResBo buildPayInfo(PayOrderReq payReq, String prePayId) {
        
        PrePayInfoResBo prePay = new PrePayInfoResBo();
        prePay.setOutTradeNo(payReq.tradeNo());
        prePay.setAppId(wxPayConfig.getAppId());
        prePay.setPrePayId(prePayId);
        prePay.setExpireTime(System.currentTimeMillis() + PAY_EXPIRE_TIME);
        return prePay;
    }

    public PayCallbackBo queryOrder(String outTradeNo) {
        QueryOrderByOutTradeNoRequest request = new QueryOrderByOutTradeNoRequest();
        request.setMchid(wxPayConfig.getMerchantId());
        request.setOutTradeNo(outTradeNo);
        Transaction transaction = nativePayService.queryOrderByOutTradeNo(request);
        return toBo(transaction);
    }


    





    public PayCallbackBo payCallback(HttpServletRequest request) {
        RequestParam requestParam = new RequestParam.Builder()
                .serialNumber(request.getHeader("Wechatpay-Serial"))
                .nonce(request.getHeader("Wechatpay-Nonce"))
                .timestamp(request.getHeader("Wechatpay-Timestamp"))
                .signature(request.getHeader("Wechatpay-Signature"))
                .body(HttpRequestUtil.readReqData(request))
                .build();
        log.info("微信回调v3 >>>>>>>>>>>>>>>>> {}", JsonUtil.toStr(requestParam));

        NotificationConfig config = new RSAAutoCertificateConfig.Builder()
                .merchantId(wxPayConfig.getMerchantId())
                .privateKey(wxPayConfig.getPrivateKeyContent())
                .merchantSerialNumber(wxPayConfig.getMerchantSerialNumber())
                .apiV3Key(wxPayConfig.getApiV3Key())
                .build();

        NotificationParser parser = new NotificationParser(config);
        
        Transaction transaction = parser.parse(requestParam, Transaction.class);
        log.info("微信支付回调 成功，解析: {}", JsonUtil.toStr(transaction));
        return toBo(transaction);
    }

    






    @Transactional
    public <T> ResponseEntity refundCallback(HttpServletRequest request, Function<T, Boolean> refundCallback) {
        RequestParam requestParam = new RequestParam.Builder()
                .serialNumber(request.getHeader("Wechatpay-Serial"))
                .nonce(request.getHeader("Wechatpay-Nonce"))
                .timestamp(request.getHeader("Wechatpay-Timestamp"))
                .signature(request.getHeader("Wechatpay-Signature"))
                .body(HttpRequestUtil.readReqData(request))
                .build();
        log.info("微信退款回调v3 >>>>>>>>>>>>>>>>> {}", JsonUtil.toStr(requestParam));

        NotificationConfig config = new RSAAutoCertificateConfig.Builder()
                .merchantId(wxPayConfig.getMerchantId())
                .privateKey(wxPayConfig.getPrivateKeyContent())
                .merchantSerialNumber(wxPayConfig.getMerchantSerialNumber())
                .apiV3Key(wxPayConfig.getApiV3Key())
                .build();

        NotificationParser parser = new NotificationParser(config);

        try {
            
            RefundNotification refundNotify = parser.parse(requestParam, RefundNotification.class);
            log.info("微信退款回调 成功，解析: {}", JsonUtil.toStr(refundNotify));
            boolean ans = refundCallback.apply((T) refundNotify);
            if (ans) {
                
                return ResponseEntity.status(HttpStatus.OK).build();
            } else {
                
                return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
            }
        } catch (ValidationException e) {
            log.error("微信退款回调v3java失败=" + e.getMessage(), e);
        }
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
    }


    private PayCallbackBo toBo(Transaction transaction) {
        String outTradeNo = transaction.getOutTradeNo();
        RechargeStatusEnum payStatus = switch (transaction.getTradeState()) {
            case SUCCESS:
                yield RechargeStatusEnum.SUCCEED;
            case NOTPAY:
                yield RechargeStatusEnum.NOT_PAY;
            case USERPAYING:
                yield RechargeStatusEnum.PAYING;
            default:
                yield RechargeStatusEnum.FAIL;
        };
        Long payTime = transaction.getSuccessTime() != null ? wxDayToTimestamp(transaction.getSuccessTime()) : null;
        return new PayCallbackBo(outTradeNo, payTime, transaction.getTransactionId(), payStatus);
    }

    





    public static Long wxDayToTimestamp(String day) {
        LocalDateTime parse = LocalDateTime.parse(day, WX_PAY_FORMATTER);
        return LocalDateTime.from(parse).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
    }


    @Getter
    public enum RechargeStatusEnum {
        NOT_PAY(0, "待支付"),
        PAYING(1, "支付中"),
        SUCCEED(2, "支付成功"),
        FAIL(3, "支付失败"),
        ;
        private Integer value;
        private String desc;

        RechargeStatusEnum(Integer value, String desc) {
            this.value = value;
            this.desc = desc;
        }
    }

    public record PayOrderReq(
            


            String tradeNo,
            


            String description,
            


            int amount) {
    }

    public record PayCallbackBo(
            


            String outTradeNo,
            


            Long successTime,

            


            String thirdTransactionId,

            


            RechargeStatusEnum payStatus) {
    }

    




    @Data
    @Accessors(chain = true)
    public static class PrePayInfoResBo {
        


        private String outTradeNo;

        


        private String appId;

        


        private String nonceStr;

        private String prePackage;

        private String paySign;

        private String timeStamp;

        private String signType;

        




        private String prePayId;

        


        private Long expireTime;
    }
}
