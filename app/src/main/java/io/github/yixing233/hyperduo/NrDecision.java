package io.github.yixing233.hyperduo;

/** Per-data-subscription state. Only a verified vendor answer can override stale Android info. */
final class NrDecision {
    static final int UNKNOWN = -1, BASIC = 1, ADVANCED = 2;
    final int subId;
    int icon = UNKNOWN;
    boolean displayAdvanced;
    Boolean flymeCa;
    Boolean connected;

    NrDecision(int subId) {
        this.subId = subId;
    }

    boolean accepts(int source, int current) {
        return subId >= 0 && source == subId && current == subId;
    }

    // Android network types LTE (NSA), NR (SA), and Xiaomi's unconverted NR_CA.
    static boolean ready(boolean registered, int tech, int nrState) {
        return registered && nrState == 3 && (tech == 13 || tech == 20 || tech == 30);
    }

    boolean advanced() {
        if (Boolean.FALSE.equals(connected)) return false;
        if (icon == BASIC) return false;
        if (Boolean.TRUE.equals(connected) && (icon == ADVANCED || Boolean.TRUE.equals(flymeCa))) {
            return true;
        }
        return displayAdvanced;
    }

    static String label(String stock, boolean manual, boolean auto, boolean advanced) {
        return "5G".equals(stock) && (manual || (auto && advanced)) ? "5GA" : stock;
    }
}
