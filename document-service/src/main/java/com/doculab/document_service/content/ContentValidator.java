package com.doculab.document_service.content;

import com.doculab.document_service.config.DocuLabProperties;
import com.doculab.document_service.enums.DocumentType;
import com.doculab.document_service.exceptions.Errors;
import com.fasterxml.jackson.core.JacksonException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.ObjectReader;
import org.springframework.stereotype.Component;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;
import org.xml.sax.SAXParseException;
import org.xml.sax.helpers.DefaultHandler;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;
import org.yaml.snakeyaml.error.YAMLException;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import java.io.IOException;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;

/**
 * Checks that content is well-formed for its document type. Parsers are configured for
 * untrusted input: no XML DTDs or external entities, and YAML limited to plain data.
 */
@Component
public class ContentValidator {

    private final ObjectReader jsonReader;
    private final int maxBytes;

    public ContentValidator(ObjectMapper objectMapper, DocuLabProperties properties) {
        this.jsonReader = objectMapper.reader().with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS);
        this.maxBytes = properties.documents().maxContentBytes();
    }

    public void validate(DocumentType type, String content) {
        if (content.getBytes(StandardCharsets.UTF_8).length > maxBytes) {
            throw Errors.contentTooLarge(maxBytes);
        }
        switch (type) {
            case JSON -> validateJson(content);
            case YAML -> validateYaml(content);
            case XML -> validateXml(content);
            case MARKDOWN, MERMAID -> { /* free text */ }
        }
    }

    private void validateJson(String content) {
        try {
            jsonReader.readTree(content);
        } catch (JacksonException e) {
            throw Errors.invalidContent("JSON", e.getOriginalMessage());
        } catch (IOException e) {
            throw Errors.invalidContent("JSON", "unreadable");
        }
        if (content.isBlank()) {
            throw Errors.invalidContent("JSON", "empty document");
        }
    }

    private void validateYaml(String content) {
        LoaderOptions options = new LoaderOptions();
        options.setAllowDuplicateKeys(false);
        options.setMaxAliasesForCollections(50);   // guards against "billion laughs" alias bombs
        options.setNestingDepthLimit(100);
        options.setCodePointLimit(maxBytes);
        Yaml yaml = new Yaml(new SafeConstructor(options));
        try {
            for (Object ignored : yaml.loadAll(content)) {
                // consume every document so errors anywhere are reported
            }
        } catch (YAMLException e) {
            throw Errors.invalidContent("YAML", firstLine(e.getMessage()));
        }
    }

    private void validateXml(String content) {
        try {
            DocumentBuilder builder = secureXmlFactory().newDocumentBuilder();
            builder.setErrorHandler(new DefaultHandler() {
                @Override
                public void error(SAXParseException e) throws SAXException {
                    throw e;
                }
            });
            builder.parse(new InputSource(new StringReader(content)));
        } catch (SAXException e) {
            throw Errors.invalidContent("XML", firstLine(e.getMessage()));
        } catch (ParserConfigurationException | IOException e) {
            throw Errors.invalidContent("XML", "unreadable");
        }
    }

    private static DocumentBuilderFactory secureXmlFactory() throws ParserConfigurationException {
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
        factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
        factory.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false);
        factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
        factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
        factory.setXIncludeAware(false);
        factory.setExpandEntityReferences(false);
        factory.setNamespaceAware(true);
        return factory;
    }

    private static String firstLine(String message) {
        if (message == null) {
            return "parse error";
        }
        int newline = message.indexOf('\n');
        String line = newline < 0 ? message : message.substring(0, newline);
        return line.length() > 200 ? line.substring(0, 200) : line;
    }
}
