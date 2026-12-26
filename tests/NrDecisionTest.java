package io.github.yixing233.hyperduo;

public final class NrDecisionTest {
    private static int checks;
    private static void expect(boolean result, String name) {
        checks++;
        if (!result) throw new AssertionError(name);
    }

    public static void main(String[] args) {
        NrDecision card = new NrDecision(9);
        expect(card.accepts(9, 9), "selected SIM");
        expect(!card.accepts(12, 9), "secondary SIM must not raise 5GA");
        expect(!card.accepts(9, 12), "queued report after SIM switch");
        expect(!new NrDecision(-1).accepts(-1, -1), "invalid SIM");
        for (int tech : new int[]{0, 1, 13, 18, 19, 20, 30}) {
            for (int nr = -1; nr <= 3; nr++) {
                expect(!NrDecision.ready(false, tech, nr), "no PS registration");
                expect(NrDecision.ready(true, tech, nr) == (nr == 3 && (tech == 13 || tech == 20 || tech == 30)),
                        "registered tech=" + tech + " nr=" + nr);
            }
        }
        card.icon = NrDecision.ADVANCED;
        expect(!card.advanced(), "wait for registration");
        card.connected = true;
        expect(card.advanced(), "QTI 2 despite no Android override");
        card.flymeCa = true;
        card.displayAdvanced = true;
        card.icon = NrDecision.BASIC;
        expect(!card.advanced(), "QTI 2 to 1 overrides stale Android and Flyme flags");
        card.icon = NrDecision.UNKNOWN;
        card.displayAdvanced = false;
        expect(card.advanced(), "Flyme CA without phone observer");
        card.connected = false;
        card.displayAdvanced = true;
        expect(!card.advanced(), "loss of service");
        card.connected = null;
        expect(card.advanced(), "standard Android fallback");
        expect(!new NrDecision(12).advanced(), "fresh subscription");
        for (String stock : new String[]{"", "4G", "4G+", "5G E", "5G+", "5GA"}) {
            expect(stock.equals(NrDecision.label(stock, true, false, false)), "manual keeps " + stock);
            expect(stock.equals(NrDecision.label(stock, false, true, true)), "auto keeps " + stock);
        }
        expect("5GA".equals(NrDecision.label("5G", false, true, true)), "auto");
        expect("5G".equals(NrDecision.label("5G", false, true, false)), "auto fallback");
        expect("5GA".equals(NrDecision.label("5G", true, false, false)), "manual");
        expect("5G".equals(NrDecision.label("5G", false, false, true)), "stock mode");
        System.out.println("PASS: " + checks + " NR and label assertions");
    }
}
