package com.harness.agent.collabora;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.harness.agent.config.CollaboraProperties;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import org.junit.jupiter.api.Test;

class CollaboraDiscoveryServiceTest {

    @Test
    void parsesOnlyNativeEditActionsAndRewritesContainerUrlToPublicOrigin() throws Exception {
        String xml =
                """
                <wopi-discovery><net-zone name="external-http">
                  <app name="writer">
                    <action ext="docx" name="edit" urlsrc="http://collabora:9980/browser/123/cool.html?"/>
                    <action ext="docx" name="view" urlsrc="http://collabora:9980/browser/123/cool.html?view=1"/>
                    <action ext="odt" name="edit" urlsrc="/browser/123/cool.html?"/>
                  </app>
                  <app name="calc">
                    <action ext="xlsx" name="edit" urlsrc="http://collabora:9980/browser/123/cool.html?lang=zh"/>
                    <action ext="csv" name="edit" urlsrc="http://collabora:9980/browser/123/cool.html?"/>
                  </app>
                  <app name="other">
                    <action ext="docx" name="edit" urlsrc="http://should-not-win/"/>
                  </app>
                </net-zone></wopi-discovery>
                """;
        Map<String, String> actions =
                CollaboraDiscoveryService.parseActions(xml.getBytes(StandardCharsets.UTF_8));

        assertEquals(
                "http://collabora:9980/browser/123/cool.html?", actions.get("docx"));
        assertEquals("http://collabora:9980/browser/123/cool.html?lang=zh", actions.get("xlsx"));

        CollaboraProperties properties = new CollaboraProperties();
        properties.setPublicUrl("https://office.example.com/prefix/");
        CollaboraDiscoveryService service = new CollaboraDiscoveryService(properties);
        assertEquals(
                "https://office.example.com/prefix/browser/123/cool.html?lang=zh",
                service.exposePublicUrl(actions.get("xlsx")));
    }
}
