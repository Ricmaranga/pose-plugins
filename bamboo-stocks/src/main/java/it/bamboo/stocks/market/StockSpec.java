package it.bamboo.stocks.market;

import java.util.List;

/**
 * A company as stocks.yml describes it.
 *
 * @param id          the ticker, upper case (what players type)
 * @param icon        a material name or {@code head-<base64>}
 * @param startPrice  its price when it is first listed
 * @param volatility  typical move in one day (0.03 = 3%)
 * @param drift       average change per year (0.05 = +5%)
 * @param enabled     false: not traded and not shown; the shares players hold are kept
 * @param goodNews    its own good headlines (empty = the ones in config.yml)
 * @param badNews     its own bad headlines (empty = the ones in config.yml)
 */
public record StockSpec(String id, String name, String icon, List<String> description, double startPrice,
                        double volatility, double drift, boolean enabled, List<String> goodNews, List<String> badNews) {

    public StockSpec {
        description = List.copyOf(description);
        goodNews = List.copyOf(goodNews);
        badNews = List.copyOf(badNews);
    }
}
