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

package org.geysermc.discordbot.http.pages.moderation;

import net.dv8tion.jda.api.entities.User;
import org.geysermc.discordbot.GeyserBot;
import org.geysermc.discordbot.http.html.Base;
import org.geysermc.discordbot.http.html.Element;
import org.geysermc.discordbot.http.html.FAIcon;
import org.geysermc.discordbot.http.pages.elements.ScriptButton;
import org.geysermc.discordbot.storage.BadImage;

import java.util.List;

public class BadImagesPage extends Base {
    public BadImagesPage(User user) {
        super(user);
    }

    @Override
    public void addContent(Element container) {
        List<BadImage> images = GeyserBot.storageManager.getBadImages();

        container.addInnerElement(Element.h2().addInnerElement("Bad Images (" + images.size() + ")"));

        if (images.isEmpty()) {
            container.addInnerElement(
                    Element.div("flex flex-col items-center text-center gap-2 mt-12")
                            .addInnerElement(new FAIcon("images")
                                    .addClass("text-5xl text-gray-400 dark:text-gray-600 mb-2"))
                            .addInnerElement(Element.p().addInnerElement("There are no bad images stored in the database."))
            );
            return;
        }

        container.addInnerElement(Element.p()
                .addClass("mb-4 text-sm")
                .addInnerElement("Images are blurred by default. Hover or click an image to reveal it."));

        Element grid = Element.div("grid gap-4");
        grid.addField("style", "grid-template-columns: repeat(auto-fill, minmax(280px, 1fr));");

        for (BadImage image : images) {
            grid.addInnerElement(createImageCard(image));
        }

        container.addInnerElement(grid);
    }

    private static Element createImageCard(BadImage image) {
        String hashPreview = image.similarityHash().length() > 24
                ? image.similarityHash().substring(0, 24) + "..."
                : image.similarityHash();

        Element preview = Element.div("flex items-center justify-center bg-gray-300 dark:bg-gray-950 h-48 overflow-hidden")
                .addInnerElement(
                        Element.img("data:image/png;base64," + image.b64SourceImg(), "Bad Image #" + image.id(),
                                "max-h-48 w-full object-contain blur-md hover:blur-none transition cursor-pointer")
                                .addField("onclick", "this.classList.toggle('blur-md')")
                );

        Element removeButton = new ScriptButton("Remove", """
                if (!confirm('Remove bad image #%d from the database?')) return;

                fetch(window.location.origin + %s, {
                    method: 'POST',
                    headers: { 'Accept': 'application/json' }
                })
                .then(response => response.json())
                .then(data => {
                    if (data.code === 200) {
                        window.location.reload();
                    } else {
                        alert(data.message || 'Something went wrong.');
                    }
                });
                """.formatted(image.id(), Element.jsString("/api/bad-images/remove/" + image.id(), false)), "red");

        return Element.div("flex flex-col overflow-hidden rounded-xl bg-gray-200 dark:bg-gray-900 shadow-sm")
                .addInnerElement(preview)
                .addInnerElement(
                        Element.div("flex flex-col gap-1 p-4")
                                .addInnerElement(Element.of("h3", "text-base font-semibold")
                                        .addInnerElement("Bad Image #" + image.id()))
                                .addInnerElement(Element.of("p", "text-xs font-mono text-gray-600 dark:text-gray-400 truncate")
                                        .addSafeInnerElement(hashPreview))
                )
                .addInnerElement(
                        Element.div("flex px-4 pb-4")
                                .addInnerElement(removeButton)
                );
    }
}
