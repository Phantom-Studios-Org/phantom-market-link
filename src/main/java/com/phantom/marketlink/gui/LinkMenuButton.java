package com.phantom.marketlink.gui;

import com.phantom.marketlink.LinkState;
import com.phantom.marketlink.PhantomMarketLink;
import fi.dy.masa.malilib.gui.GuiBase;
import fi.dy.masa.malilib.gui.button.ButtonGeneric;
import fi.dy.masa.malilib.util.StringUtils;

// PhantomMarket button on Litematica's main menu (bottom-right).
public final class LinkMenuButton {

    private LinkMenuButton() {
    }

    private static final int WIDTH = 160;
    private static final int HEIGHT = 20;
    private static final int MARGIN = 12;
    private static final int GAP = 4;

    public static void addTo(GuiBase gui) {
        // width/height: inherited Screen fields, present on all versions
        int x = gui.width - WIDTH - MARGIN;
        int y = gui.height - HEIGHT - 6;

        ButtonGeneric button = new ButtonGeneric(x, y, WIDTH, HEIGHT, label());
        // MaLiLib 0.31 (26.4) takes an IButtonActionHandler that returns "handled";
        // the void IButtonActionListener is deprecated there (its default returns true).
        //? if mc264 {
        /*gui.addButton(button, (b, mouseButton) -> {
            onClick();
            return true;
        });
        *///?} else {
        gui.addButton(button, (b, mouseButton) -> onClick());
        //?}

        addRecordButton(gui, x, y - HEIGHT - GAP);

        // live label refresh: background threads call this on the client thread on state change
        PhantomMarketLink hub = PhantomMarketLink.get();
        if (hub != null) {
            hub.setButtonRefresh(() -> {
                try {
                    button.setDisplayString(label());
                } catch (Throwable ignored) {
                    // button may be orphaned once the screen closed
                }
            });
        }
    }

    // only while recording or next to an own build sent from PhantomMarket
    private static void addRecordButton(GuiBase gui, int x, int y) {
        PhantomMarketLink hub = PhantomMarketLink.get();
        if (hub == null || !hub.canRecord()) {
            return;
        }
        ButtonGeneric record = new ButtonGeneric(x, y, WIDTH, HEIGHT, recordLabel());
        //? if mc264 {
        /*gui.addButton(record, (b, mouseButton) -> {
            hub.onRecordClicked();
            record.setDisplayString(recordLabel());
            return true;
        });
        *///?} else {
        gui.addButton(record, (b, mouseButton) -> {
            hub.onRecordClicked();
            record.setDisplayString(recordLabel());
        });
        //?}
    }

    private static String recordLabel() {
        PhantomMarketLink hub = PhantomMarketLink.get();
        if (hub != null && hub.recorder().isActive()) {
            return tr("phantom_market_link.button.record_stop", hub.recorder().eventCount());
        }
        return tr("phantom_market_link.button.record");
    }

    private static void onClick() {
        PhantomMarketLink hub = PhantomMarketLink.get();
        if (hub != null) {
            hub.onButtonClicked();
        }
    }

    public static String label() {
        PhantomMarketLink hub = PhantomMarketLink.get();
        LinkState state = hub != null ? hub.state() : LinkState.LOGGED_OUT;
        String detail = hub != null ? hub.detail() : null;
        return switch (state) {
            case LOGGED_OUT -> tr("phantom_market_link.button.login");
            case LOGGING_IN -> detail != null
                    ? tr("phantom_market_link.button.code", detail)
                    : tr("phantom_market_link.button.logging_in");
            case CONNECTING -> tr("phantom_market_link.button.connecting");
            case CONNECTED -> tr("phantom_market_link.button.connected", detail != null ? detail : "");
            case RECONNECTING -> tr("phantom_market_link.button.reconnecting");
        };
    }

    private static String tr(String key, Object... args) {
        return StringUtils.translate(key, args);
    }
}
