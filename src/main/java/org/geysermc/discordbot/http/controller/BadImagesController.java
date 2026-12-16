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

package org.geysermc.discordbot.http.controller;

import jakarta.servlet.http.HttpServletRequest;
import net.dv8tion.jda.api.entities.User;
import org.geysermc.discordbot.GeyserBot;
import org.geysermc.discordbot.http.PageUtils;
import org.geysermc.discordbot.http.pages.Error;
import org.geysermc.discordbot.http.pages.moderation.BadImagesPage;
import org.geysermc.discordbot.permissions.PermissionManager;
import org.geysermc.discordbot.permissions.UserPermissions;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class BadImagesController {
    @GetMapping("/bad-images")
    public ResponseEntity<String> index(HttpServletRequest request, @AuthenticationPrincipal OAuth2User principal) {
        User user = resolveUser(principal);
        if (user == null) {
            return PageUtils.getResponse(request, principal, new Error(null, HttpStatus.UNAUTHORIZED, "You must be logged in to view this page."), HttpStatus.UNAUTHORIZED);
        }

        if (!PermissionManager.hasPermission(user, UserPermissions.MANAGE_BAD_IMAGES)) {
            return PageUtils.getResponse(request, principal, new Error(user, HttpStatus.FORBIDDEN, "You do not have permission to manage bad images."), HttpStatus.FORBIDDEN);
        }

        return PageUtils.getResponse(request, principal, new BadImagesPage(user));
    }

    @PostMapping("/api/bad-images/remove/{id}")
    public ResponseEntity<String> remove(@AuthenticationPrincipal OAuth2User principal, @PathVariable String id) {
        User user = resolveUser(principal);
        if (user == null) {
            return PageUtils.getJsonResponse(HttpStatus.UNAUTHORIZED, "You must be signed in to access this endpoint.");
        }

        if (!PermissionManager.hasPermission(user, UserPermissions.MANAGE_BAD_IMAGES)) {
            return PageUtils.getJsonResponse(HttpStatus.FORBIDDEN, "You do not have permission to manage bad images.");
        }

        int imageId;
        try {
            imageId = Integer.parseInt(id);
        } catch (NumberFormatException e) {
            return PageUtils.getJsonResponse(HttpStatus.BAD_REQUEST, "An invalid image ID was provided.");
        }

        if (GeyserBot.storageManager.getBadImage(imageId) == null) {
            return PageUtils.getJsonResponse(HttpStatus.NOT_FOUND, "No bad image with that ID was found.");
        }

        GeyserBot.storageManager.removeBadImage(imageId);

        return PageUtils.getJsonResponse(HttpStatus.OK, "Bad image removed.");
    }

    private static User resolveUser(OAuth2User principal) {
        if (principal == null) return null;
        String userId = principal.getAttribute("id");
        return userId == null ? null : GeyserBot.getJDA().retrieveUserById(userId).complete();
    }
}
