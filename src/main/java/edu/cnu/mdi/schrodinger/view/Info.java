package edu.cnu.mdi.schrodinger.view;

import edu.cnu.mdi.view.AbstractViewInfo;

/** What the information pages of these views share. */
abstract class Info extends AbstractViewInfo {

    static final String MENU_KEY = System.getProperty("os.name", "").startsWith("Mac") ? "Cmd" : "Ctrl";

    private final StringBuilder html = new StringBuilder();

    /** Adds a heading with a bullet for each piece of plain text. */
    final void section(String heading, String... bullets) {
        html.append("<p><b>").append(escape(heading)).append("</b></p><ul>");
        for (String bullet : bullets) {
            html.append("<li>").append(escape(bullet)).append("</li>");
        }
        html.append("</ul>");
    }

    @Override
    public final String getUsageHtml() {
        return html.toString();
    }

    private static String escape(String text) {
        return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    @Override
    protected String getAccentColorHex() {
        return "#2b5fb0";
    }

    @Override
    public String getFooter() {
        return "MDI Schr\u00f6dinger";
    }
}
