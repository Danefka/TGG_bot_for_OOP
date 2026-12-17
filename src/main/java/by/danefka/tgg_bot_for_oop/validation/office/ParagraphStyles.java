package by.danefka.tgg_bot_for_oop.validation.office;

import static by.danefka.tgg_bot_for_oop.validation.office.OdfPackage.*;

import org.w3c.dom.*;

import java.util.*;

final class ParagraphStyles {
    private final Map<String, Element> styles = new HashMap<>();
    private Element defaults;

    ParagraphStyles(OdfPackage file) {
        if (file.styles != null) index(file.styles);
        index(file.content);
    }

    private void index(Document doc) {
        for (Element s : elements(doc.getDocumentElement(), STYLE, "style"))
            if ("paragraph".equals(s.getAttributeNS(STYLE, "family")))
                styles.put(s.getAttributeNS(STYLE, "name"), s);
        for (Element s : elements(doc.getDocumentElement(), STYLE, "default-style"))
            if ("paragraph".equals(s.getAttributeNS(STYLE, "family"))) defaults = s;
    }

    String property(Element paragraph, String name) {
        String current = paragraph.getAttributeNS(TEXT, "style-name");
        Set<String> seen = new HashSet<>();
        while (!current.isEmpty() && seen.add(current)) {
            Element style = styles.get(current);
            if (style == null) break;
            String value = value(style, name);
            if (!value.isEmpty()) return value;
            current = style.getAttributeNS(STYLE, "parent-style-name");
        }
        return defaults == null ? "" : value(defaults, name);
    }

    private String value(Element style, String name) {
        for (Element props : children(style, STYLE, "paragraph-properties"))
            if (props.hasAttributeNS(FO, name)) return props.getAttributeNS(FO, name);
        return "";
    }

    static double millimetres(String length) {
        if (length.length() < 3) return Double.NaN;
        try {
            double amount = Double.parseDouble(length.substring(0, length.length() - 2));
            return amount
                    * switch (length.substring(length.length() - 2)) {
                        case "cm" -> 10;
                        case "mm" -> 1;
                        case "in" -> 25.4;
                        case "pt" -> 25.4 / 72;
                        default -> Double.NaN;
                    };
        } catch (NumberFormatException e) {
            return Double.NaN;
        }
    }
}
