package by.danefka.tgg_bot_for_oop.validation;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import by.danefka.tgg_bot_for_oop.model.*;
import by.danefka.tgg_bot_for_oop.validation.office.OfficeChecker;
import by.danefka.tgg_bot_for_oop.validation.program.ProgramChecker;
import by.danefka.tgg_bot_for_oop.validation.robot.RobotChecker;

import org.junit.jupiter.api.Test;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.*;

class CheckerTest {
    private static Task task(TaskType type, Map<String, Object> rubric) {
        var task = mock(Task.class);
        when(task.getType()).thenReturn(type);
        when(task.getRubric()).thenReturn(rubric);
        return task;
    }

    private static Submission source(String s) {
        return Submission.file("solution.txt", s.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void robotChecksOneCellAndTermination() {
        var checker = new RobotChecker();
        var t = task(TaskType.ROBOT, Map.of("widths", List.of(1, 5)));
        assertThat(
                        checker.check(
                                        t,
                                        source(
                                                "алг\n"
                                                    + "нач\n"
                                                    + "закрасить\n"
                                                    + "нц пока справа свободно\n"
                                                    + "вправо\n"
                                                    + "закрасить\n"
                                                    + "кц\n"
                                                    + "кон"))
                                .correct())
                .isTrue();
        assertThat(checker.check(t, source("вправо")).feedback()).contains("стеной");
        assertThat(checker.check(t, source("нц пока слева стена\nкц")).feedback())
                .contains("лимит");
    }

    @Test
    void checkerAcceptsInheritedIndentInDifferentUnits() throws Exception {
        var checker = new OfficeChecker();
        var task =
                task(
                        TaskType.ODT,
                        Map.of("title", "ТЕМА", "body", "Текст", "table", List.of(List.of("X"))));
        String xml =
                """
                <office:document-content xmlns:office="urn:oasis:names:tc:opendocument:xmlns:office:1.0"
                 xmlns:style="urn:oasis:names:tc:opendocument:xmlns:style:1.0" xmlns:text="urn:oasis:names:tc:opendocument:xmlns:text:1.0"
                 xmlns:fo="urn:oasis:names:tc:opendocument:xmlns:xsl-fo-compatible:1.0" xmlns:table="urn:oasis:names:tc:opendocument:xmlns:table:1.0">
                 <office:automatic-styles>
                   <style:style style:family="paragraph" style:name="T"><style:paragraph-properties fo:text-align="center"/></style:style>
                   <style:style style:family="paragraph" style:name="Base"><style:paragraph-properties fo:text-align="justify" fo:text-indent="10mm"/></style:style>
                   <style:style style:family="paragraph" style:name="Child" style:parent-style-name="Base"/>
                 </office:automatic-styles>
                 <office:body><office:text><text:h text:style-name="T">ТЕМА</text:h><text:p text:style-name="Child">Текст</text:p>
                 <table:table><table:table-row><table:table-cell><text:p>X</text:p></table:table-cell></table:table-row></table:table>
                 </office:text></office:body></office:document-content>
                """;
        assertThat(checker.check(task, odf("text", xml)).correct()).isTrue();
        var bad =
                checker.check(
                        task,
                        odf(
                                "text",
                                xml.replace("10mm", "0cm").replace(">Текст", "><text:s/>Текст")));
        assertThat(bad.feedback()).contains("отступ");
        assertThatThrownBy(() -> checker.check(task, odf("presentation", xml)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> checker.check(task, odf("text", "<!DOCTYPE x>" + xml)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void presentationCountsImagesPerSlide() throws Exception {
        String ns = "urn:oasis:names:tc:opendocument:xmlns:";
        String slide =
                "<d:page><t:p>Графы</t:p><d:frame><d:image><o:binary-data>AA==</o:binary-data></d:image></d:frame></d:page>";
        String xml =
                "<o:document-content xmlns:o=\""
                        + ns
                        + "office:1.0\" xmlns:t=\""
                        + ns
                        + "text:1.0\" xmlns:d=\""
                        + ns
                        + "drawing:1.0\"><o:body><o:presentation>"
                        + slide
                        + "</o:presentation></o:body></o:document-content>";
        var t = task(TaskType.ODP, Map.of("title", "Графы", "images", List.of(1)));
        assertThat(new OfficeChecker().check(t, odf("presentation", xml)).correct()).isTrue();
        assertThat(
                        new OfficeChecker()
                                .check(
                                        t,
                                        odf(
                                                "presentation",
                                                xml.replace(
                                                        "<o:binary-data>AA==</o:binary-data>", "")))
                                .correct())
                .isFalse();
    }

    @Test
    void sourceTableNeedsResultsAndChart() throws Exception {
        try (var in = getClass().getResourceAsStream("/materials/uchastniki.ods")) {
            var t =
                    task(
                            TaskType.ODS,
                            Map.of(
                                    "results",
                                    Map.of("Участников", 5),
                                    "categories",
                                    Map.of("А", 3, "Б", 2)));
            assertThat(
                            new OfficeChecker()
                                    .check(t, Submission.file("input.ods", in.readAllBytes()))
                                    .feedback())
                    .contains("Участников", "Диаграмма");
        }
    }

    @Test
    void programCannotRunOnHostWhenRunnerDisabled() {
        var checker = new ProgramChecker(false, "python:3.13-alpine");
        assertThatThrownBy(() -> checker.check(task(TaskType.PYTHON, Map.of()), source("print(1)")))
                .hasMessageContaining("не засчитана");
    }

    @Test
    @org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable(
            named = "TRAINER_TEST_RUNNER",
            matches = "true")
    void pythonRunsInIsolatedEnvironmentAndReportsWrongOutput() {
        var checker = new ProgramChecker(true, "python:3.13-alpine");
        var t =
                task(
                        TaskType.PYTHON,
                        Map.of("tests", List.of(Map.of("input", "4\n", "output", "8"))));
        assertThat(checker.check(t, source("print(int(input()) * 2)")).correct()).isTrue();
        assertThat(checker.check(t, source("print(0)")).feedback())
                .contains("Тест 1", "Ожидалось: 8", "Получено: 0");
    }

    static Submission odf(String type, String xml) throws IOException {
        var bytes = new ByteArrayOutputStream();
        try (var out = new ZipOutputStream(bytes)) {
            for (var entry :
                    Map.of(
                                    "mimetype",
                                    "application/vnd.oasis.opendocument." + type,
                                    "content.xml",
                                    xml)
                            .entrySet()) {
                out.putNextEntry(new ZipEntry(entry.getKey()));
                out.write(entry.getValue().getBytes(StandardCharsets.UTF_8));
                out.closeEntry();
            }
        }
        return Submission.file("work", bytes.toByteArray());
    }
}
