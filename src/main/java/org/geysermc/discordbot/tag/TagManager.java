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

import net.dv8tion.jda.api.EmbedBuilder;
import net.dv8tion.jda.api.components.buttons.Button;
import net.dv8tion.jda.api.components.buttons.ButtonStyle;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.events.interaction.component.ButtonInteractionEvent;
import net.dv8tion.jda.api.events.message.MessageReceivedEvent;
import net.dv8tion.jda.api.events.session.ReadyEvent;
import net.dv8tion.jda.api.hooks.ListenerAdapter;
import org.apache.commons.io.FileUtils;
import org.geysermc.discordbot.listeners.ErrorAnalyzer;
import org.geysermc.discordbot.storage.ServerConfiguration;
import org.geysermc.discordbot.util.BotColors;
import org.geysermc.discordbot.util.PropertiesManager;
import org.jspecify.annotations.NonNull;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Stream;

public class TagManager extends ListenerAdapter {
    private static final Logger log = LoggerFactory.getLogger(TagManager.class);
    private final Map<Long, Map<String, Tag>> TAGS = new ConcurrentHashMap<>();
    private final Map<Long, Map<String, IssueTag>> ISSUE_RESPONSES = new ConcurrentHashMap<>();
    private final Map<Long, Map<String, String>> SELF_HELP = new ConcurrentHashMap<>();

    public record LoadedTags(Map<String, Tag> tags, Map<String, IssueTag> issueResponses, Map<String, String> selfHelp) {
    }

    public boolean refreshTags(Guild guild) throws IOException {
        String repoUrl = ServerConfiguration.TAG_REPO.get(guild);
        if (repoUrl == null || repoUrl.isBlank()) return false;

        File targetDir = new File("tags", guild.getId());
        if (targetDir.exists()) {
            FileUtils.deleteDirectory(targetDir);
        }

        log.info("[{} Tags] Fetching new tags from {}.", guild.getName(), repoUrl);
        Process gitProcess = Runtime.getRuntime().exec(new String[]{"git", "clone", repoUrl, targetDir.getPath()});

        Thread t = new Thread(() -> {
            log.info("[{} Tags] Waiting for fetch to complete.", guild.getName());
            try {
                gitProcess.waitFor();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new RuntimeException(e);
            }
            log.info("[{} Tags] Completed fetch! Loading tags...", guild.getName());

            try {
                LoadedTags loaded = loadFromPath(targetDir.toPath());
                setTagsForGuild(guild.getIdLong(), loaded);

                FileUtils.deleteDirectory(targetDir);
            } catch (IOException e) {
                throw new RuntimeException(e);
            }
        });
        t.start();

        return true;
    }

    public void setTagsForGuild(long guildId, LoadedTags loaded) {
        TAGS.put(guildId, loaded.tags());
        ISSUE_RESPONSES.put(guildId, loaded.issueResponses());
        SELF_HELP.put(guildId, loaded.selfHelp());
    }

    public Tag getTag(Guild guild, String tagName) {
        if (guild == null || tagName == null) return null;
        Map<String, Tag> tags = TAGS.get(guild.getIdLong());
        if (tags == null || tags.isEmpty()) return null;

        return tags.get(tagName.toLowerCase(Locale.ROOT));
    }

    public Map<String, Tag> getTags(Guild guild) {
        if (guild == null) return Map.of();
        return TAGS.getOrDefault(guild.getIdLong(), Map.of());
    }

    public Map<String, IssueTag> getIssueResponses(Guild guild) {
        if (guild == null) return Map.of();
        return ISSUE_RESPONSES.getOrDefault(guild.getIdLong(), Map.of());
    }

    public Map<String, String> getSelfHelp(Guild guild) {
        if (guild == null) return Map.of();
        return SELF_HELP.getOrDefault(guild.getIdLong(), Map.of());
    }

    public static LoadedTags loadFromPath(Path path) throws IOException {
        Map<String, Tag> tags = new HashMap<>();
        Map<String, IssueTag> issueResponses = new HashMap<>();
        Map<String, String> selfHelp = new HashMap<>();
        loadFromPath(path, tags, issueResponses, selfHelp);
        return new LoadedTags(tags, issueResponses, selfHelp);
    }

    private static void loadFromPath(Path path, Map<String, Tag> tags, Map<String, IssueTag> issueResponses, Map<String, String> selfHelp) throws IOException {
        if (Files.notExists(path)) return;

        if (Files.isDirectory(path)) {
            if (path.getFileName().toString().equals(".git")) return;
            try (Stream<Path> entries = Files.list(path)) {
                for (Path p : entries.toList()) {
                    loadFromPath(p, tags, issueResponses, selfHelp);
                }
            }
        } else if (Files.isRegularFile(path)) {
            String filename = path.getFileName().toString();
            if (!filename.endsWith(".tag")) {
                log.warn("{} is in the tag directory but is not a valid tag!", filename);
                return;
            }

            String name = filename.substring(0, filename.length() - 4).toLowerCase(Locale.ROOT);

            String data = Files.readString(path);

            String[] splitData = data.split("---", 2);
            if (splitData.length == 1) {
                log.warn("{} has no header, cannot load this tag!", name);
                return;
            }

            Map<String, String> headerData = new HashMap<>();
            String header = splitData[0];
            String rawContent = splitData[1].trim();
            List<Button> buttons = new ArrayList<>();
            List<String> aliases = new ArrayList<>();
            String[] issueTriggers = null;
            String[] selfHelpTriggers = null;

            int lineNum = 1;
            for (String headerLine : header.split("\\R")) {
                if (headerLine.isBlank()) {
                    lineNum++;
                    continue;
                }
                if (!headerLine.contains(":")) {
                    log.warn("Invalid header line at line {} in {}.", lineNum, filename);
                    lineNum++;
                    continue;
                }

                String[] headerLineParts = headerLine.split(":", 2);
                String key = headerLineParts[0].trim();
                String value = headerLineParts[1].trim();

                switch (key) {
                    case "type", "hidden" -> headerData.put(key, value.toLowerCase(Locale.ROOT));
                    case "aliases" -> aliases.addAll(Arrays.stream(value.split(","))
                            .map(String::trim)
                            .filter(s -> !s.isEmpty())
                            .toList());
                    case "issues" -> issueTriggers = value.split("\\|\\|");
                    case "help" -> selfHelpTriggers = value.split("\\|\\|");
                    case "button" -> {
                        String[] buttonData = value.replace("[", "").replace(")", "").split("]\\(");
                        if (buttonData.length == 2) {
                            buttons.add(Button.link(buttonData[1], buttonData[0]));
                        }
                    }
                    case "tagButton" -> {
                        String[] buttonData = value.split(",");
                        boolean ephemeral = buttonData[3].equals("true");
                        buttons.add(Button.of(
                                ButtonStyle.fromKey(Integer.parseInt(buttonData[2])),
                                "tag-" + (ephemeral ? "silent-" : "") + buttonData[1],
                                buttonData[0]
                        ));
                    }
                    default -> headerData.put(key, value);
                }

                lineNum++;
            }

            String type = headerData.get("type");
            if (type == null) {
                log.warn("Missing tag type for tag '{}'! Ignoring tag.", name);
                return;
            }

            boolean hidden = Boolean.parseBoolean(headerData.get("hidden"));

            switch (type) {
                case "embed" -> {
                    Tag tag = new EmbedTag(
                            name, buttons, headerData.get("title"), rawContent,
                            headerData.get("color"), headerData.get("titleUrl"),
                            headerData.get("image"), hidden
                    );
                    tags.put(name, tag);
                    for (String alias : aliases) {
                        tags.put(alias.toLowerCase(Locale.ROOT), tag);
                    }
                }
                case "text", "raw" -> {
                    Tag tag = new ContentTag(name, buttons, rawContent, hidden);
                    tags.put(name, tag);
                    for (String alias : aliases) {
                        tags.put(alias.toLowerCase(Locale.ROOT), tag);
                    }
                }
                case "issue-only" -> {
                    if (issueTriggers == null) {
                        log.warn("Tag '{}' has no issues listed but is of type 'issue-only'.", name);
                    }
                }
                default -> {
                    log.warn("Unexpected tag type '{}' for tag '{}'! Ignoring tag.", type, name);
                    return;
                }
            }

            if (issueTriggers != null) {
                String issueTitle = headerData.getOrDefault("title", issueTriggers[0].trim());
                IssueTag issueTag = new IssueTag(issueTitle, rawContent);
                for (String issue : issueTriggers) {
                    String filtered = ErrorAnalyzer.filterIssueForProcessing(issue);
                    if (!filtered.isEmpty()) {
                        issueResponses.put(filtered, issueTag);
                    }
                }
            }

            if (selfHelpTriggers != null) {
                for (String help : selfHelpTriggers) {
                    String trimmed = help.trim();
                    if (!trimmed.isEmpty()) {
                        selfHelp.put(trimmed, rawContent);
                    }
                }
            }
        }
    }

    @Override
    public void onReady(@NonNull ReadyEvent event) {
        for (Guild guild : event.getJDA().getGuilds()) {
            try {
                if (!refreshTags(guild)) {
                    log.warn("Unable to load tags of {}, the repo URL is invalid.", guild.getName());
                }
            } catch (IOException e) {
                log.error("Error while refreshing tags for {}.", guild.getName(), e);
            }
        }
    }

    @Override
    public void onMessageReceived(@NonNull MessageReceivedEvent event) {
        if (!event.isFromGuild() || event.isWebhookMessage() || event.getAuthor().isBot()) return;

        Map<String, Tag> tags = TAGS.get(event.getGuild().getIdLong());

        if (tags == null || tags.isEmpty()) return;

        String rawContent = event.getMessage().getContentRaw();
        String prefix = PropertiesManager.getPrefix();
        String tagName = null;
        if (rawContent.startsWith(prefix.repeat(2))) {
            tagName = rawContent.substring(prefix.length() * 2);
        } else if (rawContent.startsWith(prefix + "tag ")) {
            tagName = rawContent.substring((prefix + "tag ").length());
        }

        if (tagName == null) return;

        tagName = tagName.split(" ")[0].toLowerCase(Locale.ROOT);

        if (tags.containsKey(tagName)) {
            event.getMessage().reply(tags.get(tagName).create()).queue();
        } else {
            event.getMessage().replyEmbeds(new EmbedBuilder()
                    .setDescription("Unknown tag name!")
                    .setColor(BotColors.FAILURE.getColor())
                    .build()).queue();
        }
    }

    @Override
    public void onButtonInteraction(@NonNull ButtonInteractionEvent event) {
        if (!event.isFromGuild()) return;
        String id = event.getInteraction().getCustomId();
        if (id.startsWith("tag-")) {
            String tagName;
            boolean ephemeral = false;
            if (id.startsWith("tag-silent-")) {
                tagName = id.substring(11);
                ephemeral = true;
            } else {
                tagName = id.substring(4);
            }

            tagName = tagName.toLowerCase(Locale.ROOT);
            Map<String, Tag> tags = TAGS.get(event.getGuild().getIdLong());

            if (tags == null || tags.isEmpty() || !tags.containsKey(tagName)) {
                event.replyEmbeds(new EmbedBuilder()
                        .setDescription("Unknown tag name!")
                        .setColor(BotColors.FAILURE.getColor())
                        .build()).setEphemeral(ephemeral).queue();
                return;
            }

            event.reply(tags.get(tagName).create()).setEphemeral(ephemeral).queue();
        }
    }
}
