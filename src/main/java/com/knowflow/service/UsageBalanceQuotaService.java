package com.knowflow.service;

import com.knowflow.config.UsageQuotaProperties;
import com.knowflow.exception.RateLimitExceededException;
import com.knowflow.model.DailyReqCountStat;
import com.knowflow.model.DailyUsageStat;
import com.knowflow.model.UserTokenRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class UsageBalanceQuotaService extends UsageQuotaService {

    private static final Logger logger = LoggerFactory.getLogger(UsageBalanceQuotaService.class);
    private static final DateTimeFormatter DAY_FORMATTER = DateTimeFormatter.ISO_LOCAL_DATE;

    private final UserTokenService userTokenService;

    public UsageBalanceQuotaService(StringRedisTemplate stringRedisTemplate,
                                    UsageQuotaProperties properties,
                                    UserTokenService userTokenService
    ) {
        super(stringRedisTemplate, properties);
        this.userTokenService = userTokenService;
    }

    public TokenReservation reserveLlmTokens(String userId, int estimatedPromptTokens, int maxCompletionTokens) {
        if (!isQuotaManaged(userId)) {
            return TokenReservation.noop("llm", userId);
        }

        int reserveTokens = Math.max(estimatedPromptTokens, 0) + Math.max(maxCompletionTokens, 0);
        reserveTokens = Math.max(reserveTokens, 1);

        
        if (!userTokenService.hasEnoughLlmTokens(userId, reserveTokens)) {
            Long balance = userTokenService.getLlmTokenBalance(userId);
            throw new RateLimitExceededException(
                    "LLM Token 余额不足，预估需要：" + reserveTokens + ", 当前余额：" + balance, 0);
        }

        
        
        return new TokenReservation(
                "llm", userId, "", "",
                reserveTokens, reserveTokens,
                0, false, true
        );
    }

    public TokenReservation reserveEmbeddingTokens(String userId, List<String> texts) {
        if (!isQuotaManaged(userId)) {
            return TokenReservation.noop("embedding", userId);
        }

        int estimatedTokens = Math.max(estimateEmbeddingTokens(texts), 1);

        
        if (!userTokenService.hasEnoughEmbeddingTokens(userId, estimatedTokens)) {
            Long balance = userTokenService.getEmbeddingTokenBalance(userId);
            throw new RateLimitExceededException(
                    "Embedding Token 余额不足，预估需要：" + estimatedTokens + ", 当前余额：" + balance, 0);
        }

        
        return new TokenReservation(
                "embedding", userId, "", "",
                estimatedTokens, estimatedTokens,
                0, false, true
        );
    }

    



    @Transactional(rollbackFor = Exception.class)
    public void recordChatRequest(String userId) {
        if (!isQuotaManaged(userId)) {
            return;
        }

        userTokenService.updateUserDailyChatCount(userId, LocalDate.now());
    }

    





    @Transactional(rollbackFor = Exception.class)
    public void settleReservation(TokenReservation reservation, int actualTokens) {
        if (reservation == null || reservation.noop()) {
            return;
        }

        if (reservation.quotaKey().isBlank()) {
            if (actualTokens <= 0) {
                return;
            }

            
            try {
                
                userTokenService.incrementUserTotalRequestCount(reservation.scope(), reservation.userId());

                
                if ("llm".equals(reservation.scope())) {
                    userTokenService.consumeLlmTokens(reservation.userId(), actualTokens);
                    logger.info("用户 {} 结算 LLM Token: {}, 剩余额度从预留中扣减",
                            reservation.userId(), actualTokens);
                } else if ("embedding".equals(reservation.scope())) {
                    userTokenService.consumeEmbeddingTokens(reservation.userId(), actualTokens);
                    logger.info("用户 {} 结算 Embedding Token: {}, 剩余额度从预留中扣减",
                            reservation.userId(), actualTokens);
                }
            } catch (Exception e) {
                logger.error("结算用户 Token 失败：userId={}, scope={}, tokens={}",
                        reservation.userId(), reservation.scope(), actualTokens, e);
                throw e;
            }
        } else {
            super.settleReservation(reservation, actualTokens);
        }
    }


    




    public Map<String, UserUsageSnapshot> getSnapshots(List<String> userIds) {
        Map<String, UserUsageSnapshot> result = new LinkedHashMap<>();
        if (userIds == null || userIds.isEmpty()) {
            return result;
        }

        for (String userId : userIds) {
            result.put(userId, new UserUsageSnapshot(
                    currentDay(),
                    userTokenService.getUserDailyChatCount(userId, LocalDate.now()),
                    buildQuotaView("llm", userId, properties.getLlm()),
                    buildQuotaView("embedding", userId, properties.getEmbedding())
            ));
        }
        return result;
    }

    






    private QuotaView buildQuotaView(String scope, String userId, UsageQuotaProperties.DailyTokenQuota quota) {
        if (!isQuotaManaged(userId) || !quota.isEnabled()) {
            return new QuotaView(false, 0, 0, 0, 0);
        }

        
        long limit, balance;
        if ("llm".equals(scope)) {
            balance = userTokenService.getLlmTokenBalance(userId);
            limit = userTokenService.getUserLlmTotalIncreaseTokens(userId);
        } else {
            balance = userTokenService.getEmbeddingTokenBalance(userId);
            limit = userTokenService.getUserEmbeddingTotalIncreaseTokens(userId);
        }
        long usedTokens = limit - balance;
        
        long requestCount = userTokenService.getUserTotalRequestCount(scope, userId);
        return new QuotaView(true, usedTokens, limit, balance, requestCount);
    }

    private String currentDay() {
        return ZonedDateTime.now(ZoneId.systemDefault()).format(DAY_FORMATTER);
    }

    private boolean isQuotaManaged(String userId) {
        return userId != null && !userId.isBlank() && !userId.startsWith("system");
    }


    






    public List<DailyUsageAggregate> getDailyAggregates(List<String> userIds, int days) {
        int normalizedDays = Math.max(1, Math.min(days, properties.getRetentionDays()));
        LocalDate today = LocalDate.now(ZoneId.systemDefault());
        LocalDate startDay = today.minusDays(normalizedDays - 1);

        
        List<DailyUsageStat> llmStat = userTokenService.getDailyStatsByType(startDay, today, UserTokenRecord.TokenType.LLM);
        List<DailyUsageStat> embeddingStat = userTokenService.getDailyStatsByType(startDay, today, UserTokenRecord.TokenType.EMBEDDING);

        List<DailyReqCountStat> reqCountStat = userTokenService.getDailyReqCountStats(startDay, today);

        
        List<DailyUsageAggregate> result = new ArrayList<>();

        
        java.util.Map<LocalDate, DailyUsageStat> llmStatMap = llmStat.stream()
                .collect(java.util.stream.Collectors.toMap(
                        DailyUsageStat::recordDate,
                        stat -> stat,
                        (existing, replacement) -> existing
                ));

        java.util.Map<LocalDate, DailyUsageStat> embeddingStatMap = embeddingStat.stream()
                .collect(java.util.stream.Collectors.toMap(
                        DailyUsageStat::recordDate,
                        stat -> stat,
                        (existing, replacement) -> existing
                ));

        java.util.Map<LocalDate, DailyReqCountStat> reqCountStatMap = reqCountStat.stream()
                .collect(java.util.stream.Collectors.toMap(
                        DailyReqCountStat::recordDate,
                        stat -> stat,
                        (existing, replacement) -> existing
                ));

        
        for (LocalDate day = startDay; !day.isAfter(today); day = day.plusDays(1)) {
            String dayString = day.format(DAY_FORMATTER);

            DailyUsageStat llmStatForDay = llmStatMap.get(day);
            DailyUsageStat embeddingStatForDay = embeddingStatMap.get(day);
            DailyReqCountStat reqCountStatForDay = reqCountStatMap.get(day);

            result.add(new DailyUsageAggregate(
                    dayString,
                    reqCountStatForDay != null ? reqCountStatForDay.totalRequestCount() : 0L,
                    llmStatForDay != null ? llmStatForDay.totalAmount() : 0L,
                    llmStatForDay != null ? llmStatForDay.totalRequestCount() : 0L,
                    embeddingStatForDay != null ? embeddingStatForDay.totalAmount() : 0L,
                    embeddingStatForDay != null ? embeddingStatForDay.totalRequestCount() : 0L
            ));
        }

        return result;
    }
}
