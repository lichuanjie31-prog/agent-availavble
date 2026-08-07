package com.youkeda.assistant.infrastructure.mcp.browser.runtime;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ChromeSnapshotParserTest {
    private static final String SNAPSHOT = """
            ## Page content
            uid=1_0 RootWebArea "Example Domain" url="https://example.com/"
              uid=1_1 heading "Example Domain" level="1"
              uid=1_2 textbox "Search"
              uid=1_3 link "More information"
              uid=1_4 link "More information"
            """;

    private final ChromeSnapshotParser parser = new ChromeSnapshotParser();

    @Test
    void extractsPageAndExactOccurrence() {
        ChromeSnapshotParser.BrowserPage page = parser.page(SNAPSHOT, 20_000);

        assertEquals("https://example.com/", page.url());
        assertEquals("Example Domain", page.title());
        assertEquals("1_4", parser.uidByName(SNAPSHOT, "More information", 2));
    }

    @Test
    void resolvesNamedFormElementAndRejectsMissingText() {
        assertEquals("1_2", parser.formUid(SNAPSHOT, "Search"));
        assertEquals("1_2", parser.formUid(SNAPSHOT, "搜索框"));
        assertThrows(IllegalArgumentException.class,
                () -> parser.formUid(SNAPSHOT, "Missing field"));
        assertThrows(IllegalArgumentException.class,
                () -> parser.uidByName(SNAPSHOT, "Missing", 1));
    }

    @Test
    void rejectsGenericLabelWhenPageHasMultipleFormElements() {
        String snapshot = SNAPSHOT + "  uid=1_5 textbox \"Email\"\n";

        assertThrows(IllegalArgumentException.class,
                () -> parser.formUid(snapshot, "输入框"));
    }
}
