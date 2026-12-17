package by.danefka.tgg_bot_for_oop.validation;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import by.danefka.tgg_bot_for_oop.model.*;
import by.danefka.tgg_bot_for_oop.validation.office.OfficeChecker;

import org.junit.jupiter.api.Test;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.*;

class SheetSubmissionTest {
    private static final String NAMESPACES =
            """
            xmlns:office="urn:oasis:names:tc:opendocument:xmlns:office:1.0"
            xmlns:text="urn:oasis:names:tc:opendocument:xmlns:text:1.0"
            xmlns:table="urn:oasis:names:tc:opendocument:xmlns:table:1.0"
            xmlns:chart="urn:oasis:names:tc:opendocument:xmlns:chart:1.0"
            xmlns:draw="urn:oasis:names:tc:opendocument:xmlns:drawing:1.0"
            xmlns:xlink="http://www.w3.org/1999/xlink"
            """;

    @Test
    void matchesChartSeriesWithItsLabelsEvenInReverseOrder() throws IOException {
        var task = mock(Task.class);
        when(task.getType()).thenReturn(TaskType.ODS);
        when(task.getRubric())
                .thenReturn(
                        Map.of(
                                "results",
                                Map.of("Участников", 5),
                                "categories",
                                Map.of("А", 3, "Б", 2)));
        var checker = new OfficeChecker();
        assertThat(checker.check(task, sheet("3")).correct()).isTrue();
        assertThat(checker.check(task, sheet("2")).feedback()).contains("Диаграмма");
    }

    private Submission sheet(String aCount) throws IOException {
        String content =
                "<office:document-content "
                        + NAMESPACES
                        + "><table:table table:name='Data'>"
                        + row("Участников", "5")
                        + "</table:table><draw:object xlink:href='./Object"
                        + " 1'/></office:document-content>";
        String chart =
                "<office:document-content "
                        + NAMESPACES
                        + "><chart:chart"
                        + " chart:class='chart:circle'><chart:legend/><chart:plot-area><chart:categories"
                        + " table:cell-range-address='local-table.$A$1:.$A$2'/><chart:series"
                        + " chart:values-cell-range-address='local-table.$B$1:.$B$2'/></chart:plot-area><table:table"
                        + " table:name='local-table'>"
                        + row("Б", "2")
                        + row("А", aCount)
                        + "</table:table></chart:chart></office:document-content>";
        var bytes = new ByteArrayOutputStream();
        try (var out = new ZipOutputStream(bytes)) {
            for (var part :
                    Map.of(
                                    "mimetype",
                                    "application/vnd.oasis.opendocument.spreadsheet",
                                    "content.xml",
                                    content,
                                    "Object 1/content.xml",
                                    chart)
                            .entrySet()) {
                out.putNextEntry(new ZipEntry(part.getKey()));
                out.write(part.getValue().getBytes(StandardCharsets.UTF_8));
                out.closeEntry();
            }
        }
        return Submission.file("участники.ods", bytes.toByteArray());
    }

    private String row(String label, String value) {
        return "<table:table-row><table:table-cell><text:p>"
                + label
                + "</text:p></table:table-cell>"
                + "<table:table-cell office:value='"
                + value
                + "'/></table:table-row>";
    }
}
