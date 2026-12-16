/*
 * Copyright (c) 2026 Open Collaboration. https://opencollaboration.dev, GeyserMC. https://geysermc.org
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without limitation the rights
 * to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in
 * all copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 * FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 * AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 * LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN
 * THE SOFTWARE.
 *
 * @author OpenCollab, GeyserMC
 * @link https://github.com/OpenCollaboration/OpenCollabDiscordBot
 */

package org.geysermc.discordbot.tag;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TagManagerTest {
    @Test
    void loadsEmbedTextIssueOnlyHiddenAndButtons(@TempDir Path tempDir) throws IOException {
        Files.writeString(tempDir.resolve("code0.tag"), """
                type: embed
                hidden: true
                issues: Creeper for more info || InitialConnection-0
                aliases: code40, creepercode
                title: "Creeper" error code
                color: failure

                ---

                Creeper disconnect message.
                """);

        Files.writeString(tempDir.resolve("assignaddressfailure.tag"), """
                type: issue-only
                issues: java.net.BindException: Cannot assign requested address

                ---

                IP unavailable.
                """);

        Files.writeString(tempDir.resolve("help.tag"), """
                type: embed
                aliases: h
                help: help
                button: [Wiki](https://wiki.geysermc.org)

                ---

                Check the wiki.
                """);

        Files.writeString(tempDir.resolve("cat.tag"), """
                type: text

                ---

                meow
                """);

        TagManager.LoadedTags loaded = TagManager.loadFromPath(tempDir);

        // Hidden embed tag + aliases still callable, marked hidden
        Tag code0 = loaded.tags().get("code0");
        assertNotNull(code0);
        assertTrue(code0.isHidden());
        assertEquals("code0", code0.getName());
        assertEquals(code0, loaded.tags().get("creepercode"));
        assertNotNull(code0.create());

        // Visible embed tag without color + with button
        Tag help = loaded.tags().get("help");
        assertNotNull(help);
        assertFalse(help.isHidden());
        assertEquals(1, help.getButtons().size());
        assertNotNull(help.create());

        // Text tag
        Tag cat = loaded.tags().get("cat");
        assertNotNull(cat);
        assertFalse(cat.isHidden());
        assertNotNull(cat.create());

        // Issue-only tag is NOT callable as a normal tag, but IS registered as an issue response
        assertNull(loaded.tags().get("assignaddressfailure"));
        IssueTag bindIssue = loaded.issueResponses().get("java.net.bindexception: cannot assign requested address");
        assertNotNull(bindIssue);
        assertEquals("java.net.BindException: Cannot assign requested address", bindIssue.title());
        assertEquals("IP unavailable.", bindIssue.content());

        // Issue tag with explicit title header
        IssueTag creeperIssue = loaded.issueResponses().get("initialconnection-0");
        assertNotNull(creeperIssue);
        assertEquals("\"Creeper\" error code", creeperIssue.title());
        assertEquals("Creeper disconnect message.", creeperIssue.content());

        // Self-help loaded
        assertEquals("Check the wiki.", loaded.selfHelp().get("help"));
    }
}
