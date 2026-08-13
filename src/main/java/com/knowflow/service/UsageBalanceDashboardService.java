package com.knowflow.service;

import com.knowflow.model.User;
import com.knowflow.model.UserTokenRecord;
import com.knowflow.repository.UserRepository;

import java.util.Comparator;
import java.util.List;

public class UsageBalanceDashboardService extends UsageDashboardService {
    private static final int RANK_LIMIT = 5;

    private final UserRepository userRepository;
    private final UsageQuotaService usageQuotaService;
    private final UserTokenService userTokenService;

    public UsageBalanceDashboardService(UserRepository userRepository,
                                        UsageQuotaService usageQuotaService,
                                        UserTokenService userTokenService) {
        super(userRepository, usageQuotaService);
        this.userRepository = userRepository;
        this.usageQuotaService = usageQuotaService;
        this.userTokenService = userTokenService;
    }

    public UsageOverview buildOverview(int days) {
        int normalizedDays = days <= 7 ? 7 : 30;
        List<DailyUsagePoint> trends = usageQuotaService.getDailyAggregates(List.of(), normalizedDays).stream()
                .map(item -> new DailyUsagePoint(
                        item.day(),
                        item.chatRequestCount(),
                        item.llmUsedTokens(),
                        item.llmRequestCount(),
                        item.embeddingUsedTokens(),
                        item.embeddingRequestCount()
                ))
                .toList();

        DailyUsagePoint today = trends.isEmpty()
                ? new DailyUsagePoint("", 0, 0, 0, 0, 0)
                : trends.get(trends.size() - 1);

        
        var llmTopConsumers = userTokenService.getTodayTopConsumers(UserTokenRecord.TokenType.LLM, RANK_LIMIT);

        
        List<UsageRankingItem> llmRankings = llmTopConsumers.stream()
                .map(item -> buildRankingItem(item, "llm"))
                .filter(item -> item.usedTokens() > 0)
                .toList();

        
        var embeddingTopConsumers = userTokenService.getTodayTopConsumers(UserTokenRecord.TokenType.EMBEDDING, RANK_LIMIT);
        
        List<UsageRankingItem> embeddingRankings = embeddingTopConsumers.stream()
                .map(item -> buildRankingItem(item, "embedding"))
                .filter(item -> item.usedTokens() > 0)
                .toList();

        
        List<UsageAlert> llmAlerts = buildTokenAlerts(UserTokenRecord.TokenType.LLM);
        List<UsageAlert> embeddingAlerts = buildTokenAlerts(UserTokenRecord.TokenType.EMBEDDING);

        
        List<UsageAlert> alerts = new java.util.ArrayList<>();
        alerts.addAll(llmAlerts);
        alerts.addAll(embeddingAlerts);
        alerts = alerts.stream()
                .sorted(Comparator
                        .comparing((UsageAlert alert) -> alert.level().equals("critical") ? 0 : 1)
                        .thenComparing(UsageAlert::usageRatio).reversed())
                .toList();

        return new UsageOverview(normalizedDays, today, trends, llmRankings, embeddingRankings, alerts);
    }

    


    private UsageRankingItem buildRankingItem(UserTokenRecord consumer, String scope) {
        
        User user = userRepository.findById(Long.valueOf(consumer.getUserId())).orElse(null);
        String username = user != null ? user.getUsername() : "Unknown User";

        return new UsageRankingItem(
                consumer.getUserId(),
                username,
                scope,
                consumer.getAmount(),
                consumer.getBalanceBefore(),
                consumer.getBalanceAfter(),  
                consumer.getRequestCount()
        );
    }

    


    private List<UsageAlert> buildTokenAlerts(UserTokenRecord.TokenType tokenType) {
        
        var alertItems = userTokenService.getLowBalanceUsers(tokenType, 9300L);

        
        return alertItems.stream()
                .map(item -> {
                    User user = userRepository.findById(Long.parseLong(item.getUserId())).orElse(null);
                    String username = user != null ? user.getUsername() : "Unknown User";
                    String scope = tokenType == UserTokenRecord.TokenType.LLM ? "llm" : "embedding";

                    
                    String level = item.getAmount() <= 0 ? "critical" : "warning";
                    String message = item.getAmount() <= 0 ? "剩余额度已耗尽" : "剩余额度已接近上限";

                    return new UsageAlert(
                            level,
                            item.getUserId(),
                            username,
                            scope,
                            item.getAmount(),
                            item.getBalanceBefore(),
                            item.getBalanceAfter(),
                            item.getRequestCount(),
                            
                            Math.round(item.getBalanceAfter() / (double) item.getBalanceBefore() * 100) / 100.0,
                            message
                    );
                })
                .toList();
    }
}
