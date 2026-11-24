package it.bamboo.stocks;

import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;

/** Number formats for prices and changes. */
public final class Format {

    private Format() {
    }

    /** A share price: two decimals from 1 up, more below so small prices still say something (0.0123). */
    public static String number(double price) {
        double a = Math.abs(price);
        String pattern = a >= 1 || a == 0 ? "#,##0.00" : a >= 0.01 ? "0.0000" : "0.000000";
        DecimalFormat df = new DecimalFormat(pattern, DecimalFormatSymbols.getInstance(Locale.US));
        df.setRoundingMode(RoundingMode.HALF_UP);
        return df.format(price);
    }

    /** A change given as a share: {@code 0.0231 -> "+2.31%"}, {@code -0.012 -> "-1.20%"}, {@code 0 -> "0.00%"}. */
    public static String percent(double share) {
        double pct = share * 100;
        String s = String.format(Locale.US, "%.2f", Math.abs(pct));
        if (s.equals("0.00")) return "0.00%";
        return (pct > 0 ? "+" : "-") + s + "%";
    }
}
