
package tn.esprit.exchangeservice.dto;

public record ExchangeStatisticsResponse(
        long totalExchanges,
        long pending,
        long accepted,
        long rejected,
        long cancelled,
        long completed,
        double completionRate
) {
}
