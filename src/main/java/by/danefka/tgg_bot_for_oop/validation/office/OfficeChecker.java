package by.danefka.tgg_bot_for_oop.validation.office;

import static by.danefka.tgg_bot_for_oop.validation.office.OdfPackage.*;

import by.danefka.tgg_bot_for_oop.model.*;
import by.danefka.tgg_bot_for_oop.validation.*;

import org.springframework.stereotype.Component;
import org.w3c.dom.*;
import org.xml.sax.SAXException;

import java.io.IOException;
import java.util.*;

import javax.xml.parsers.ParserConfigurationException;

@Component
public class OfficeChecker implements AnswerChecker {
    @Override
    public boolean supports(TaskType t) {
        return t == TaskType.ODT || t == TaskType.ODP || t == TaskType.ODS;
    }

    @Override
    public CheckResult check(Task task, Submission submission) {
        try {
            return switch (task.getType()) {
                case ODT -> document(new OdfPackage(submission.bytes(), "text"), task.getRubric());
                case ODP ->
                        slides(
                                new OdfPackage(submission.bytes(), "presentation"),
                                task.getRubric());
                case ODS ->
                        new SheetChecker()
                                .check(
                                        new OdfPackage(submission.bytes(), "spreadsheet"),
                                        task.getRubric());
                default -> throw new IllegalStateException();
            };
        } catch (IOException | SAXException | ParserConfigurationException e) {
            throw new IllegalArgumentException(
                    "Не удалось прочитать файл "
                            + task.getType()
                            + ". Проверь формат и сохрани файл ещё раз.");
        }
    }

    private CheckResult document(OdfPackage file, Map<String, Object> rules) {
        var problems = new ArrayList<String>();
        var styles = new ParagraphStyles(file);
        var root = file.content.getDocumentElement();
        var bodies = elements(root, OFFICE, "text");
        if (bodies.isEmpty()) throw new IllegalArgumentException("Отсутствует текст документа.");
        List<Element> paragraphs = new ArrayList<>();
        for (var tag : List.of("p", "h")) paragraphs.addAll(elements(bodies.getFirst(), TEXT, tag));
        paragraphs.removeIf(
                p -> {
                    for (Node n = p.getParentNode(); n != null; n = n.getParentNode())
                        if (TABLE.equals(n.getNamespaceURI()) && "table".equals(n.getLocalName()))
                            return true;
                    return false;
                });
        var title = paragraphs.stream().filter(p -> text(p).equals(rules.get("title"))).findFirst();
        if (title.isEmpty()) problems.add("Заголовок: воспроизведи текст из образца.");
        else if (!"center".equals(styles.property(title.get(), "text-align")))
            problems.add("Заголовок: выровняй по центру.");
        var body = paragraphs.stream().filter(p -> text(p).equals(rules.get("body"))).findFirst();
        if (body.isEmpty()) problems.add("Основной абзац: сверь текст с образцом.");
        else {
            Element p = body.get();
            if (!"justify".equals(styles.property(p, "text-align")))
                problems.add("Основной абзац: выровняй по ширине.");
            double indent = ParagraphStyles.millimetres(styles.property(p, "text-indent"));
            if (!(Math.abs(indent - 10) < 0.15))
                problems.add("Основной абзац: задай отступ первой строки 1 см в свойствах абзаца.");
        }
        var tables = elements(bodies.getFirst(), TABLE, "table");
        if (tables.isEmpty()
                || !SheetChecker.textRows(tables.getFirst()).equals(rules.get("table")))
            problems.add("Таблица: проверь строки, столбцы и содержимое ячеек по образцу.");
        return CheckResult.criteria(problems);
    }

    private CheckResult slides(OdfPackage file, Map<String, Object> rules) {
        var problems = new ArrayList<String>();
        var slides = elements(file.content.getDocumentElement(), DRAW, "page");
        var counts = (List<?>) rules.get("images");
        if (slides.size() != counts.size())
            problems.add(
                    "Количество слайдов: ожидается "
                            + counts.size()
                            + ", найдено "
                            + slides.size()
                            + ".");
        if (!slides.isEmpty()
                && elements(slides.getFirst(), TEXT, "p").stream()
                        .noneMatch(p -> text(p).equals(rules.get("title"))))
            problems.add("Титульный слайд: проверь название.");
        for (int i = 0; i < Math.min(slides.size(), counts.size()); i++) {
            Element slide = slides.get(i);
            long images =
                    elements(slide, DRAW, "frame").stream()
                            .filter(
                                    frame ->
                                            elements(frame, DRAW, "image").stream()
                                                    .anyMatch(
                                                            img -> {
                                                                String path =
                                                                        img.getAttributeNS(
                                                                                        XLINK,
                                                                                        "href")
                                                                                .replaceFirst(
                                                                                        "^\\./",
                                                                                        "");
                                                                return file.contains(path)
                                                                        || !elements(
                                                                                        img,
                                                                                        OFFICE,
                                                                                        "binary-data")
                                                                                .isEmpty();
                                                            }))
                            .count();
            int needed = ((Number) counts.get(i)).intValue();
            if (images != needed)
                problems.add(
                        "Слайд "
                                + (i + 1)
                                + ": изображений "
                                + images
                                + ", требуется "
                                + needed
                                + ".");
            if (elements(slide, TEXT, "p").stream().allMatch(p -> text(p).isBlank()))
                problems.add("Слайд " + (i + 1) + ": добавь текст.");
        }
        var result = CheckResult.criteria(problems);
        return new CheckResult(
                result.correct(),
                result.feedback()
                        + "\n"
                        + "Самопроверка: подходят ли иллюстрации к тексту и хорошо ли читаются"
                        + " подписи?");
    }
}
