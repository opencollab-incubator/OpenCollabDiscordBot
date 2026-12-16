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

package org.geysermc.discordbot.storage;

import net.dv8tion.jda.api.entities.User;
import net.dv8tion.jda.api.entities.UserSnowflake;
import org.geysermc.discordbot.util.PropertiesManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.time.Instant;
import java.util.List;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SqliteStorageManagerTest {
    private SqliteStorageManager storage;

    @AfterEach
    void tearDown() {
        if (storage != null) {
            storage.closeStorage();
        }
    }

    private SqliteStorageManager openStorage(Path dbFile) throws Exception {
        Properties props = new Properties();
        props.setProperty("db-database", dbFile.toAbsolutePath().toString());
        PropertiesManager.loadProperties(props);

        storage = new SqliteStorageManager();
        storage.setupStorage();
        return storage;
    }

    @Test
    void storesPerServerBansAppealsAndBadImages(@TempDir Path tempDir) throws Exception {
        SqliteStorageManager db = openStorage(tempDir.resolve("test.db"));

        long guildA = 111L;
        long guildB = 222L;
        UserSnowflake bannedUser = User.fromId(999L);

        // Bans include origin guild
        db.addBan(new BanData(999L, guildA, Instant.ofEpochSecond(1_700_000_000L), null, "Spam"));
        BanData loadedBan = db.getBan(999L);
        assertNotNull(loadedBan);
        assertEquals(guildA, loadedBan.guildId());
        assertEquals("Spam", loadedBan.reason());

        // Appeals include origin guild and are filterable by guild
        int appealId = db.addAppeal(bannedUser, guildA, "Please unban me");
        assertTrue(appealId > 0);

        Appeal appeal = db.getAppeal(appealId);
        assertNotNull(appeal);
        assertEquals(guildA, appeal.guildId());
        assertNull(appeal.actionTime());
        assertEquals(Appeal.State.PENDING, appeal.state());

        assertEquals(1, db.getAppealsForGuild(guildA, 10).size());
        assertTrue(db.getAppealsForGuild(guildB, 10).isEmpty());

        // Bad images return database ID and can be removed
        int imgId1 = db.addBadImage(new BadImage("abc-def", "iVBORw0KGgo="));
        int imgId2 = db.addBadImage(new BadImage("123-456", "iVBORw0KGgo="));
        assertTrue(imgId1 > 0);
        assertTrue(imgId2 > imgId1);

        List<BadImage> allImages = db.getBadImages();
        assertEquals(2, allImages.size());
        assertNotNull(db.getBadImage(imgId1));

        db.removeBadImage(imgId1);
        assertNull(db.getBadImage(imgId1));
        assertEquals(1, db.getBadImages().size());
        assertEquals(imgId2, db.getBadImages().getFirst().id());
    }

    @Test
    void migratesLegacyBansAndAppealsTables(@TempDir Path tempDir) throws Exception {
        Path dbFile = tempDir.resolve("legacy.db");

        // Create legacy schema without guild columns
        try (Connection conn = DriverManager.getConnection("jdbc:sqlite:" + dbFile.toAbsolutePath());
             Statement stmt = conn.createStatement()) {
            stmt.executeUpdate("CREATE TABLE `appeals` (`id` INTEGER NOT NULL PRIMARY KEY AUTOINCREMENT, `action_time` INTEGER NOT NULL, `time` INTEGER NOT NULL, `user` INTEGER NOT NULL, `message` TEXT NOT NULL, `state` INTEGER NOT NULL);");
            stmt.executeUpdate("CREATE TABLE `bans` (`user` INTEGER NOT NULL PRIMARY KEY, `issued_on` INTEGER NOT NULL, `expires_at` INTEGER NOT NULL, `reason` TEXT NOT NULL);");
            stmt.executeUpdate("INSERT INTO `bans` (`user`, `issued_on`, `expires_at`, `reason`) VALUES (42, 1000, -1, 'old ban');");
        }

        SqliteStorageManager db = openStorage(dbFile);
        BanData legacyBan = db.getBan(42L);
        assertNotNull(legacyBan);
        assertEquals(0L, legacyBan.guildId());
        assertEquals("old ban", legacyBan.reason());

        int newAppealId = db.addAppeal(User.fromId(42L), 777L, "Migrated appeal");
        assertTrue(newAppealId > 0);
        Appeal migratedAppeal = db.getAppeal(newAppealId);
        assertNotNull(migratedAppeal);
        assertEquals(777L, migratedAppeal.guildId());
    }
}
