package by.danefka.tgg_bot_for_oop.validation.office;

import static by.danefka.tgg_bot_for_oop.validation.office.OdfPackage.*;

import by.danefka.tgg_bot_for_oop.validation.CheckResult;

import org.w3c.dom.*;
import org.xml.sax.SAXException;

import java.io.IOException;
import java.util.*;
import java.util.regex.*;

import javax.xml.parsers.ParserConfigurationException;

final class SheetChecker {
    private static final Pattern ADDRESS = Pattern.compile("(?:(.+)\\.)?([A-Za-z]+)([1-9][0-9]*)");

    static List<List<String>> textRows(Element table) {
        List<List<String>> result = new ArrayList<>();
        for (Element row : elements(table, TABLE, "table-row")) {
            if (result.size() >= 128) break;
            List<String> cells = new ArrayList<>();
            for (Node n = row.getFirstChild();
                    n != null && cells.size() < 64;
                    n = n.getNextSibling()) {
                if (!(n instanceof Element c)
                        || !TABLE.equals(c.getNamespaceURI())
                        || !Set.of("table-cell", "covered-table-cell").contains(c.getLocalName()))
                    continue;
                String value =
                        c.hasAttributeNS(OFFICE, "value")
                                ? c.getAttributeNS(OFFICE, "value")
                                : text(c);
                cells.addAll(
                        Collections.nCopies(
                                repeat(c, "number-columns-repeated", 64 - cells.size()), value));
            }
            while (!cells.isEmpty() && cells.getLast().isBlank()) cells.removeLast();
            result.addAll(
                    Collections.nCopies(
                            repeat(row, "number-rows-repeated", 128 - result.size()), cells));
        }
        while (!result.isEmpty() && result.getLast().isEmpty()) result.removeLast();
        return result;
    }

    private static int repeat(Element e, String attr, int limit) {
        String s = e.getAttributeNS(TABLE, attr);
        if (s.isEmpty()) return 1;
        try {
            return Math.clamp(Long.parseLong(s), 1, limit);
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException("Неверный размер таблицы.");
        }
    }

    CheckResult check(OdfPackage file, Map<String, Object> rules)
            throws IOException, SAXException, ParserConfigurationException {
        var sheets = new LinkedHashMap<String, Element>();
        for (Element table : elements(file.content.getDocumentElement(), TABLE, "table"))
            sheets.put(table.getAttributeNS(TABLE, "name"), table);
        var problems = new ArrayList<String>();
        var answers = (Map<?, ?>) rules.get("results");
        for (var answer : answers.entrySet()) {
            boolean found =
                    sheets.values().stream()
                            .anyMatch(
                                    sheet ->
                                            hasLabelledAnswer(
                                                    sheet, answer.getKey(), answer.getValue()));
            if (!found)
                problems.add("Проверь результат справа от подписи «" + answer.getKey() + "».");
        }
        boolean chartOk = false;
        for (Element object : elements(file.content.getDocumentElement(), DRAW, "object")) {
            String path =
                    object.getAttributeNS(XLINK, "href").replaceFirst("^\\./", "") + "/content.xml";
            if (!file.contains(path)) continue;
            var chartDoc = file.xml(path);
            for (var chart : elements(chartDoc.getDocumentElement(), CHART, "chart"))
                if (validChart(chart, sheets, (Map<?, ?>) rules.get("categories"))) chartOk = true;
        }
        if (!chartOk)
            problems.add("Диаграмма: проверь круговой тип, легенду, группы и значения секторов.");
        return CheckResult.criteria(problems);
    }

    private boolean hasLabelledAnswer(Element sheet, Object label, Object expected) {
        for (Element row : elements(sheet, TABLE, "table-row")) {
            String previous = "";
            for (Element cell : cells(row)) {
                String value = cellValue(cell);
                if (previous.equals(label) && equalNumber(value, expected)) return true;
                previous = value;
            }
        }
        return false;
    }

    private List<Element> cells(Element row) {
        var result = new ArrayList<Element>();
        for (Node n = row.getFirstChild(); n != null; n = n.getNextSibling())
            if (n instanceof Element e
                    && TABLE.equals(e.getNamespaceURI())
                    && Set.of("table-cell", "covered-table-cell").contains(e.getLocalName()))
                result.add(e);
        return result;
    }

    private String cellValue(Element cell) {
        return cell.hasAttributeNS(OFFICE, "value")
                ? cell.getAttributeNS(OFFICE, "value")
                : text(cell);
    }

    private boolean validChart(Element chart, Map<String, Element> sheets, Map<?, ?> expected) {
        if (!chart.getAttributeNS(CHART, "class").endsWith(":circle")
                || elements(chart, CHART, "legend").isEmpty()) return false;
        var categories = elements(chart, CHART, "categories");
        var series = elements(chart, CHART, "series");
        if (categories.isEmpty() || series.size() != 1) return false;
        var data = new HashMap<>(sheets);
        for (var table : elements(chart, TABLE, "table"))
            data.put(table.getAttributeNS(TABLE, "name"), table);
        var labels =
                range(
                        data,
                        categories.getFirst().getAttributeNS(TABLE, "cell-range-address"),
                        expected.size());
        var values =
                range(
                        data,
                        series.getFirst().getAttributeNS(CHART, "values-cell-range-address"),
                        expected.size());
        if (labels.size() != expected.size()
                || labels.size() != values.size()
                || new HashSet<>(labels).size() != labels.size()) return false;
        for (int i = 0; i < labels.size(); i++)
            if (!equalNumber(values.get(i), expected.get(labels.get(i)))) return false;
        return true;
    }

    private record Cell(String sheet, int row, int col) {}

    private Cell cell(String s) {
        Matcher m = ADDRESS.matcher(s.replace("$", "").replace("'", "").replaceFirst("^\\.", ""));
        if (!m.matches() || m.group(2).length() > 3 || m.group(3).length() > 7) return null;
        int col = 0;
        for (char c : m.group(2).toUpperCase(Locale.ROOT).toCharArray())
            col = 26 * col + c - 'A' + 1;
        return new Cell(m.group(1), Integer.parseInt(m.group(3)) - 1, col - 1);
    }

    private List<String> range(Map<String, Element> data, String address, int expectedSize) {
        String[] parts = address.split(":", -1);
        Cell first = cell(parts[0]), last = parts.length == 2 ? cell(parts[1]) : first;
        if (parts.length > 2
                || first == null
                || last == null
                || !data.containsKey(first.sheet)
                || (last.sheet != null && !first.sheet.equals(last.sheet))) return List.of();
        int height = last.row - first.row + 1, width = last.col - first.col + 1;
        if (width < 1
                || height < 1
                || (width != 1 && height != 1)
                || (long) width * height != expectedSize) return List.of();
        var rows = elements(data.get(first.sheet), TABLE, "table-row");
        List<String> values = new ArrayList<>();
        for (int r = first.row; r <= last.row; r++) {
            Element row = atIndex(rows, r, "number-rows-repeated");
            if (row == null) return List.of();
            var cells = cells(row);
            for (int c = first.col; c <= last.col; c++) {
                Element cell = atIndex(cells, c, "number-columns-repeated");
                if (cell == null) return List.of();
                values.add(cellValue(cell));
            }
        }
        return values;
    }

    private Element atIndex(List<Element> elements, int index, String repetition) {
        for (Element element : elements) {
            int count = repeat(element, repetition, Integer.MAX_VALUE);
            if (index < count) return element;
            index -= count;
        }
        return null;
    }

    private static boolean equalNumber(String actual, Object expected) {
        try {
            return expected instanceof Number n
                    && Math.abs(Double.parseDouble(actual.replace(',', '.')) - n.doubleValue())
                            < 0.005;
        } catch (NumberFormatException e) {
            return false;
        }
    }
}
