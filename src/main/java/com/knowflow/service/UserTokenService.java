package com.knowflow.service;

import com.knowflow.config.UsageQuotaProperties;
import com.knowflow.exception.CustomException;
import com.knowflow.model.DailyReqCountStat;
import com.knowflow.model.DailyUsageStat;
import com.knowflow.model.User;
import com.knowflow.model.UserDailyChatCount;
import com.knowflow.model.UserTokenRecord;
import com.knowflow.repository.UserDailyChatCountRepository;
import com.knowflow.repository.UserTokenRecordRepository;
import com.knowflow.repository.UserRepository;
import io.micrometer.common.util.StringUtils;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;








@Slf4j
@Service
public class UserTokenService {

    private static final Logger logger = LoggerFactory.getLogger(UserTokenService.class);

    


    private static final String LLM_TOKEN_KEY_PREFIX = "user:token:llm:";

    


    private static final String EMBEDDING_TOKEN_KEY_PREFIX = "user:token:embedding:";

    private final StringRedisTemplate stringRedisTemplate;

    private final UsageQuotaProperties usageQuotaProperties;

    private final UserTokenRecordRepository userTokenRecordRepository;

    private final UserDailyChatCountRepository userDailyChatCountRepository;

    private final UserRepository userRepository;

    public UserTokenService(StringRedisTemplate stringRedisTemplate,
                            UsageQuotaProperties usageQuotaProperties,
                            UserTokenRecordRepository userTokenRecordRepository,
                            UserDailyChatCountRepository userDailyChatCountRepository,
                            UserRepository userRepository) {
        this.stringRedisTemplate = stringRedisTemplate;
        this.usageQuotaProperties = usageQuotaProperties;
        this.userTokenRecordRepository = userTokenRecordRepository;
        this.userDailyChatCountRepository = userDailyChatCountRepository;
        this.userRepository = userRepository;
    }

    





    public Long getLlmTokenBalance(String userId) {
        String key = buildLlmTokenKey(userId);
        String value = stringRedisTemplate.opsForValue().get(key);
        if (StringUtils.isBlank(value)) {
            long initToken = resolveInitToken(userId, usageQuotaProperties.getLlm());
            stringRedisTemplate.opsForValue().set(key, String.valueOf(initToken));
            
            recordTokenIncrease(userId, UserTokenRecord.TokenType.LLM, initToken, 0L, initToken, "注册赠送", null);
            return initToken;
        }
        try {
            return Long.parseLong(value);
        } catch (NumberFormatException e) {
            logger.warn("无法解析 LLM Token 余额：userId={}, value={}", userId, value);
            return 0L;
        }
    }

    





    public Long getEmbeddingTokenBalance(String userId) {
        String key = buildEmbeddingTokenKey(userId);
        String value = stringRedisTemplate.opsForValue().get(key);
        if (StringUtils.isBlank(value)) {
            long initToken = resolveInitToken(userId, usageQuotaProperties.getEmbedding());
            stringRedisTemplate.opsForValue().set(key, String.valueOf(initToken));
            
            recordTokenIncrease(userId, UserTokenRecord.TokenType.EMBEDDING, initToken, 0L, initToken, "注册赠送", null);
            return initToken;
        }
        try {
            return Long.parseLong(value);
        } catch (NumberFormatException e) {
            logger.warn("无法解析 Embedding Token 余额：userId={}, value={}", userId, value);
            return 0L;
        }
    }

    






    @Transactional(rollbackFor = Exception.class)
    public void consumeLlmTokens(String userId, int tokens) {
        if (tokens <= 0) {
            throw new CustomException("消耗的 Token 数量必须大于 0", HttpStatus.BAD_REQUEST);
        }

        String key = buildLlmTokenKey(userId);
        Long currentBalance = getLlmTokenBalance(userId);

        if (currentBalance < tokens) {
            logger.warn("用户 {} 的 LLM token 实际用量超过剩余额度：remain={}, consumer={}", userId, currentBalance, tokens);
        }

        stringRedisTemplate.opsForValue().increment(key, -tokens);
        logger.info("用户 {} 消耗 LLM Token: {}, 剩余：{}", userId, tokens, currentBalance - tokens);

        
        recordTokenConsume(userId, UserTokenRecord.TokenType.LLM, tokens, currentBalance, currentBalance - tokens);
    }

    






    @Transactional(rollbackFor = Exception.class)
    public void consumeEmbeddingTokens(String userId, int tokens) {
        if (tokens <= 0) {
            throw new CustomException("消耗的 Token 数量必须大于 0", HttpStatus.BAD_REQUEST);
        }

        String key = buildEmbeddingTokenKey(userId);
        Long currentBalance = getEmbeddingTokenBalance(userId);

        if (currentBalance < tokens) {
            logger.warn("用户 {} 的 Embedding token 实际用量超过剩余额度：remain={}, consumer={}", userId, currentBalance, tokens);
        }

        stringRedisTemplate.opsForValue().increment(key, -tokens);
        logger.info("用户 {} 消耗 Embedding Token: {}, 剩余：{}", userId, tokens, currentBalance - tokens);

        
        recordTokenConsume(userId, UserTokenRecord.TokenType.EMBEDDING, tokens, currentBalance, currentBalance - tokens);
    }


    
    private String buildQuotaKey(String scope, String userId) {
        return "quota:" + scope + ":requests:user:" + userId;
    }

    


    public void incrementUserTotalRequestCount(String scope, String userId) {
        String key = buildQuotaKey(scope, userId);
        stringRedisTemplate.opsForValue().increment(key, 1);
    }

    


    public long getUserTotalRequestCount(String scope, String userId) {
        String key = buildQuotaKey(scope, userId);
        String val = stringRedisTemplate.opsForValue().get(key);
        return StringUtils.isBlank(val) ? 0 : Long.parseLong(val);
    }

    






    public List<UserTokenRecord> getTodayTopConsumers(UserTokenRecord.TokenType tokenType, int limit) {
        LocalDate today = LocalDate.now();

        
        return userTokenRecordRepository.findTodayTopConsumersByTokenType(today, tokenType, Pageable.ofSize(limit));
    }

    





    @Transactional(rollbackFor = Exception.class)
    public void addLlmTokens(String userId, long tokens) {
        addLlmTokens(userId, tokens, "购买套餐充值", null);
    }

    







    @Transactional(rollbackFor = Exception.class)
    public void addLlmTokens(String userId, long tokens, String reason, String remark) {
        if (tokens <= 0) {
            throw new CustomException("增加的 Token 数量必须大于 0", HttpStatus.BAD_REQUEST);
        }
        String key = buildLlmTokenKey(userId);
        Long currentBalance = getLlmTokenBalance(userId);
        Long balanceAfter = safeAddTokenBalance(currentBalance, tokens);

        
        recordTokenIncrease(userId, UserTokenRecord.TokenType.LLM, tokens, currentBalance, balanceAfter, reason, remark);

        stringRedisTemplate.opsForValue().increment(key, tokens);
        logger.info("用户 {} 增加 LLM Token: {}, 当前余额：{}", userId, tokens, balanceAfter);
    }

    





    @Transactional(rollbackFor = Exception.class)
    public void addEmbeddingTokens(String userId, long tokens) {
        addEmbeddingTokens(userId, tokens, "购买套餐充值", null);
    }

    







    @Transactional(rollbackFor = Exception.class)
    public void addEmbeddingTokens(String userId, long tokens, String reason, String remark) {
        if (tokens <= 0) {
            throw new CustomException("增加的 Token 数量必须大于 0", HttpStatus.BAD_REQUEST);
        }

        String key = buildEmbeddingTokenKey(userId);
        Long currentBalance = getEmbeddingTokenBalance(userId);
        Long balanceAfter = safeAddTokenBalance(currentBalance, tokens);
        
        recordTokenIncrease(userId, UserTokenRecord.TokenType.EMBEDDING, tokens, currentBalance, balanceAfter, reason, remark);

        stringRedisTemplate.opsForValue().increment(key, tokens);
        logger.info("用户 {} 增加 Embedding Token: {}, 当前余额：{}", userId, tokens, balanceAfter);
    }

    private Long safeAddTokenBalance(Long currentBalance, long tokens) {
        try {
            return Math.addExact(currentBalance, tokens);
        } catch (ArithmeticException e) {
            throw new CustomException("Token 余额超过系统上限", HttpStatus.BAD_REQUEST);
        }
    }

    






    public boolean hasEnoughLlmTokens(String userId, int tokens) {
        Long balance = getLlmTokenBalance(userId);
        return balance >= tokens;
    }

    






    public boolean hasEnoughEmbeddingTokens(String userId, int tokens) {
        Long balance = getEmbeddingTokenBalance(userId);
        return balance >= tokens;
    }

    


    private String buildLlmTokenKey(String userId) {
        return LLM_TOKEN_KEY_PREFIX + userId;
    }

    


    private String buildEmbeddingTokenKey(String userId) {
        return EMBEDDING_TOKEN_KEY_PREFIX + userId;
    }

    private long resolveInitToken(String userId, UsageQuotaProperties.DailyTokenQuota quota) {
        long adminInitTokens = quota.getAdminInitTokens();
        if (adminInitTokens > 0 && isAdminUser(userId)) {
            return adminInitTokens;
        }
        return quota.getInitTokens();
    }

    private boolean isAdminUser(String userId) {
        if (StringUtils.isBlank(userId)) {
            return false;
        }
        try {
            return userRepository.findById(Long.parseLong(userId))
                    .map(User::getRole)
                    .filter(User.Role.ADMIN::equals)
                    .isPresent();
        } catch (NumberFormatException e) {
            logger.debug("用户 ID 不是数字，跳过管理员初始额度判断: {}", userId);
            return false;
        }
    }

    


    private void recordTokenIncrease(String userId,
                                     UserTokenRecord.TokenType tokenType,
                                     Long amount,
                                     Long balanceBefore,
                                     Long balanceAfter,
                                     String reason,
                                     String remark) {
        try {
            UserTokenRecord record = new UserTokenRecord();
            record.setUserId(userId);
            record.setRecordDate(LocalDate.now());
            record.setTokenType(tokenType);
            record.setChangeType(UserTokenRecord.ChangeType.INCREASE);
            record.setAmount(amount);
            record.setBalanceBefore(balanceBefore);
            record.setBalanceAfter(balanceAfter);
            record.setReason(reason == null ? "" : reason);
            record.setRemark(remark == null ? "" : remark);
            record.setRequestCount(0L);

            userTokenRecordRepository.save(record);
            logger.debug("记录 Token 增加：userId={}, type={}, amount={}", userId, tokenType, amount);
        } catch (Exception e) {
            logger.error("记录 Token 增加失败：userId={}, type={}, amount={}", userId, tokenType, amount, e);
        }
    }

    


    private void recordTokenConsume(String userId,
                                    UserTokenRecord.TokenType tokenType,
                                    Integer amount,
                                    Long balanceBefore,
                                    Long balanceAfter) {
        try {
            LocalDate today = LocalDate.now();

            
            userTokenRecordRepository.findByUserIdAndRecordDateAndTokenTypeAndChangeType(
                    userId, today, tokenType, UserTokenRecord.ChangeType.CONSUME
            ).ifPresentOrElse(
                    
                    existingRecord -> {
                        existingRecord.setAmount(existingRecord.getAmount() + amount);
                        existingRecord.setBalanceAfter(balanceAfter);
                        existingRecord.setRequestCount(existingRecord.getRequestCount() + 1);
                        userTokenRecordRepository.save(existingRecord);
                        logger.debug("更新 Token 消耗记录：userId={}, type={}, totalAmount={}, totalRequestCount={}",
                                userId, tokenType, existingRecord.getAmount(), existingRecord.getRequestCount());
                    },
                    
                    () -> {
                        UserTokenRecord record = new UserTokenRecord();
                        record.setUserId(userId);
                        record.setRecordDate(today);
                        record.setTokenType(tokenType);
                        record.setChangeType(UserTokenRecord.ChangeType.CONSUME);
                        record.setAmount((long) amount);
                        record.setBalanceBefore(balanceBefore);
                        record.setBalanceAfter(balanceAfter);
                        record.setReason("对话使用");
                        record.setRequestCount(1L);
                        userTokenRecordRepository.save(record);
                        logger.debug("新建 Token 消耗记录：userId={}, type={}, amount={}", userId, tokenType, amount);
                    }
            );
        } catch (Exception e) {
            logger.error("记录 Token 消耗失败：userId={}, type={}, amount={}", userId, tokenType, amount, e);
        }
    }

    







    public Page<UserTokenRecord> getUserTokenRecords(String userId, int page, int size) {
        Pageable pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt", "recordDate"));
        Page<UserTokenRecord> recordPage = userTokenRecordRepository.findByUserIdOrderByRecordDateDesc(userId, pageable);
        return recordPage;
    }

    public Long getUserLlmTotalIncreaseTokens(String userId) {
        return getUserTotalIncreaseTokens(userId, UserTokenRecord.TokenType.LLM);
    }

    public Long getUserEmbeddingTotalIncreaseTokens(String userId) {
        return getUserTotalIncreaseTokens(userId, UserTokenRecord.TokenType.EMBEDDING);
    }

    






    public Long getUserTotalIncreaseTokens(String userId, UserTokenRecord.TokenType tokenType) {
        return userTokenRecordRepository.sumAmountByUserIdAndTokenTypeAndChangeType(
                userId, tokenType, UserTokenRecord.ChangeType.INCREASE
        );
    }


    
    public long getUserDailyChatCount(String userId, LocalDate day) {
        Optional<UserDailyChatCount> record = userDailyChatCountRepository.findByUserIdAndRecordDate(userId, day);
        return record.map(UserDailyChatCount::getChatRequestCount).orElse(0L);
    }

    public void updateUserDailyChatCount(String userId, LocalDate day) {
        
        userDailyChatCountRepository.findByUserIdAndRecordDate(userId, day)
                .ifPresentOrElse(
                        record -> {
                            record.setChatRequestCount(record.getChatRequestCount() + 1);
                            userDailyChatCountRepository.save(record);
                        },
                        () -> {
                            UserDailyChatCount newRecord = new UserDailyChatCount();
                            newRecord.setUserId(userId);
                            newRecord.setRecordDate(day);
                            newRecord.setChatRequestCount(1L);
                            userDailyChatCountRepository.save(newRecord);
                        }
                );
    }


    


    public List<DailyUsageStat> getDailyStatsByType(
            LocalDate startDate,
            LocalDate endDate,
            UserTokenRecord.TokenType tokenType
    ) {
        return userTokenRecordRepository.findDailyUsageStatsByDateRangeAndTokenType(
                startDate, endDate, tokenType
        );
    }

    public List<DailyReqCountStat> getDailyReqCountStats(
            LocalDate startDate,
            LocalDate endDate
    ) {
        return userDailyChatCountRepository.findDailyChatCountStatsByDateRange(startDate, endDate);
    }

    






    public List<UserTokenRecord> getLowBalanceUsers(UserTokenRecord.TokenType tokenType,
                                                    long minBalance) {
        
        return userTokenRecordRepository.findUsersWithLowBalance(tokenType, minBalance);
    }
}
