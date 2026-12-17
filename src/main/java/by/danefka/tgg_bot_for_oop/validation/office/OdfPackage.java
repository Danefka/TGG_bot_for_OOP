package by.danefka.tgg_bot_for_oop.validation.office;

import org.w3c.dom.*;
import org.xml.sax.SAXException;
import org.xml.sax.helpers.DefaultHandler;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.*;

import javax.xml.XMLConstants;
import javax.xml.parsers.*;

/** Reads local XML parts only. All archive paths remain in memory. */
final class OdfPackage {
    static final String ODF = "urn:oasis:names:tc:opendocument:xmlns:";
    static final String TEXT = ODF + "text:1.0",
            STYLE = ODF + "style:1.0",
            DRAW = ODF + "drawing:1.0",
            TABLE = ODF + "table:1.0",
            OFFICE = ODF + "office:1.0",
            CHART = ODF + "chart:1.0",
            FO = ODF + "xsl-fo-compatible:1.0",
            XLINK = "http://www.w3.org/1999/xlink";
    private final Map<String, byte[]> parts = new HashMap<>();
    final Document content;
    final Document styles;

    OdfPackage(byte[] bytes, String mimeSuffix)
            throws IOException, SAXException, ParserConfigurationException {
        int size = 0;
        try (var zip = new ZipInputStream(new ByteArrayInputStream(bytes))) {
            for (ZipEntry e; (e = zip.getNextEntry()) != null; ) {
                if (parts.size() >= 512) throw new IOException("Слишком много вложений");
                byte[] part = zip.readNBytes(Math.min(8_000_000, 24_000_000 - size) + 1);
                size += part.length;
                if (part.length > 8_000_000
                        || size > 24_000_000
                        || parts.put(e.getName(), part) != null)
                    throw new IOException("Некорректный размер или структура архива");
            }
        }
        String mime =
                new String(parts.getOrDefault("mimetype", new byte[0]), StandardCharsets.US_ASCII);
        if (!mime.equals("application/vnd.oasis.opendocument." + mimeSuffix))
            throw new IOException("Другой тип файла");
        content = xml("content.xml");
        styles = contains("styles.xml") ? xml("styles.xml") : null;
    }

    boolean contains(String path) {
        return parts.containsKey(path);
    }

    Document xml(String path) throws IOException, SAXException, ParserConfigurationException {
        byte[] data = parts.get(path);
        if (data == null || data.length > 3_000_000)
            throw new IOException("Нет доступной XML-части");
        var f = DocumentBuilderFactory.newDefaultNSInstance();
        f.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
        f.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        f.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
        f.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
        f.setAttribute("jdk.xml.maxElementDepth", "128");
        var builder = f.newDocumentBuilder();
        builder.setErrorHandler(new DefaultHandler());
        return builder.parse(new ByteArrayInputStream(data));
    }

    static List<Element> elements(Element parent, String ns, String name) {
        var nodes = parent.getElementsByTagNameNS(ns, name);
        List<Element> result = new ArrayList<>(nodes.getLength());
        for (int i = 0; i < nodes.getLength(); i++) result.add((Element) nodes.item(i));
        return result;
    }

    static List<Element> children(Element parent, String ns, String name) {
        List<Element> result = new ArrayList<>();
        for (Node n = parent.getFirstChild(); n != null; n = n.getNextSibling()) {
            if (n instanceof Element e
                    && ns.equals(e.getNamespaceURI())
                    && name.equals(e.getLocalName())) result.add(e);
        }
        return result;
    }

    static String text(Element element) {
        StringBuilder out = new StringBuilder();
        appendText(element, out);
        return out.toString().strip().replaceAll("\\s+", " ");
    }

    private static void appendText(Node node, StringBuilder out) {
        if (node instanceof Text t) out.append(t.getData());
        else if (node instanceof Element e
                && TEXT.equals(e.getNamespaceURI())
                && Set.of("s", "tab", "line-break").contains(e.getLocalName())) out.append(' ');
        else
            for (Node n = node.getFirstChild(); n != null; n = n.getNextSibling())
                appendText(n, out);
    }
}
