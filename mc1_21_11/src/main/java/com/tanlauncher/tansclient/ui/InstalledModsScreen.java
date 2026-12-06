package com.tanlauncher.tansclient.ui;

import com.mojang.blaze3d.platform.NativeImage;
import com.tanlauncher.tansclient.util.LoadingTracker;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.fabricmc.loader.api.entrypoint.EntrypointContainer;
import net.fabricmc.loader.api.metadata.CustomValue;
import net.fabricmc.loader.api.metadata.ModMetadata;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Method;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletionException;
import java.util.concurrent.CompletableFuture;

public final class InstalledModsScreen extends MenuScaledScreen {
    private static final Logger LOGGER = LoggerFactory.getLogger("tansclient");
    private static final int ICON_SIZE = 32;
    private static final int ICON_TEXTURE_SIZE = 64;
    private static final int ROW_HEIGHT = 64;
    private static final int FOOTER_HEIGHT = 20;
    private static final Set<String> HIDDEN_IDS = Set.of(
            "minecraft", "java", "fabricloader", "fabric-api"
    );
    private static final Set<String> BUNDLED_MOD_IDS = Set.of(
            "ferritecore",
            "ferrite-core",
            "lithium",
            "immediatelyfast",
            "immediately-fast",
            "cloth-config",
            "badoptimizations",
            "language-reload",
            "fastquit",
            "fast-ip-ping",
            "krypton"
    );

    private final Screen parent;
    private final List<ModEntry> allMods;
    private final Map<String, ConfigScreenFactoryHandle> configFactories;
    private static final int ICON_CACHE_LIMIT = 64;
    private static final Map<String, TextureInfo> ICON_TEXTURES =
            new LinkedHashMap<>(ICON_CACHE_LIMIT, 0.75F, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, TextureInfo> eldest) {
                    return size() > ICON_CACHE_LIMIT;
                }
            };
    private static final Set<String> REQUESTED_ICONS = new HashSet<>();
    private static final Set<String> FAILED_ICONS = new HashSet<>();
    private final List<ModEntry> filteredMods = new ArrayList<>();
    private final List<LinkHit> renderedLinkHits = new ArrayList<>();
    private String searchText = "";
    private String selectedModId;
    private boolean showLibraries = true;
    private boolean clientOnly;
    private boolean sortById;
    private boolean filterMenuOpen;
    private boolean compactLayout;
    private boolean draggingListScrollbar;
    private boolean draggingDetailScrollbar;
    private int contentLeft;
    private int listWidth;
    private int detailLeft;
    private int detailWidth;
    private int listTop;
    private int listBottom;
    private int detailContentTop;
    private int filterPopupLeft;
    private int filterPopupTop;
    private int filterPopupWidth;
    private int visibleListHeight;
    private double targetListScroll;
    private double displayedListScroll;
    private double targetDetailScroll;
    private double displayedDetailScroll;
    private double detailContentHeight;
    private long lastFrameNanos;
    private String folderError;
    private EditBox searchBox;
    private Button filterButton;
    private Button websiteButton;
    private Button issuesButton;
    private HtrIconButton configButton;

    public InstalledModsScreen(Screen parent) {
        super(Component.literal("Mods"));
        this.parent = parent;
        this.configFactories = resolveConfigFactories();
        this.allMods = FabricLoader.getInstance().getAllMods().stream()
                .map(ModEntry::new)
                .sorted(Comparator.comparing(entry -> entry.metadata().getName(), String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    @Override
    protected void initMenu() {
        contentLeft = 8;
        int contentWidth = Math.max(1, this.width - contentLeft * 2);
        listWidth = Math.max(72, contentWidth * 44 / 100);
        detailLeft = contentLeft + listWidth + 8;
        detailWidth = Math.max(1, this.width - contentLeft - detailLeft);
        compactLayout = this.width < 500 || this.height < 300;
        listTop = compactLayout ? 52 : 78;
        listBottom = Math.max(listTop + 1, this.height - 48);
        visibleListHeight = listBottom - listTop;
        detailContentTop = listTop + (compactLayout ? 66 : 82);

        int searchY = compactLayout ? 16 : 34;
        int filterWidth = Math.min(24, listWidth);
        int searchWidth = Math.max(1, listWidth - filterWidth - 4);
        searchBox = new EditBox(this.font, contentLeft, searchY, searchWidth, 20, Component.literal("Search mods"));
        searchBox.setHint(Component.literal("Search mods"));
        searchBox.setValue(searchText);
        searchBox.setResponder(value -> {
            searchText = value;
            targetListScroll = 0;
            displayedListScroll = 0;
            refreshMods();
        });
        addRenderableWidget(searchBox);

        filterButton = Button.builder(Component.empty(), button -> filterMenuOpen = !filterMenuOpen)
                .bounds(contentLeft + searchWidth + 4, searchY, filterWidth, 20)
                .tooltip(Tooltip.create(Component.literal("Filter and sort")))
                .build();
        addRenderableWidget(filterButton);

        int actionY = listTop + (compactLayout ? 48 : 52);
        int actionHeight = compactLayout ? 16 : 20;
        int actionGap = 4;
        int configSize = Math.min(actionHeight, 20);
        int configX = detailLeft + detailWidth - 4 - configSize;
        int linkWidth = Math.max(1, (configX - detailLeft - 8 - actionGap) / 2);
        websiteButton = Button.builder(Component.literal("Website"), button -> openContact("homepage"))
                .bounds(detailLeft + 4, actionY, linkWidth, actionHeight)
                .build();
        issuesButton = Button.builder(Component.literal("Issues"), button -> openContact("issues"))
                .bounds(detailLeft + 8 + linkWidth, actionY, linkWidth, actionHeight)
                .build();
        configButton = new HtrIconButton(configX, actionY, configSize,
                Component.literal("Configure"), IconTexture.Icon.GEAR,
                button -> openConfigScreen());
        configButton.setTooltip(Tooltip.create(Component.literal("Configure this mod")));
        addRenderableWidget(websiteButton);
        addRenderableWidget(issuesButton);
        addRenderableWidget(configButton);

        int footerWidth = Math.min(300, Math.max(1, this.width - 24));
        int footerLeft = (this.width - footerWidth) / 2;
        int footerButtonWidth = Math.max(1, (footerWidth - 8) / 2);
        int footerY = this.height - FOOTER_HEIGHT - 22;
        addRenderableWidget(Button.builder(Component.literal("Open Mods Folder"), button -> openModsFolder())
                .bounds(footerLeft, footerY, footerButtonWidth, FOOTER_HEIGHT)
                .build());
        addRenderableWidget(UiActionButtons.withIcon(Button.builder(Component.literal("Done"), button -> onClose())
                .bounds(footerLeft + footerButtonWidth + 8, footerY, footerButtonWidth, FOOTER_HEIGHT)
                .build(), IconTexture.Icon.CHECK));

        refreshMods();
    }

    private void refreshMods() {
        filteredMods.clear();
        String query = searchText.toLowerCase(Locale.ROOT).trim();
        for (ModEntry entry : allMods) {
            ModMetadata metadata = entry.metadata();
            if (!showLibraries && isLibraryOrNested(entry)) {
                continue;
            }
            if (clientOnly && !isClientOnly(metadata)) {
                continue;
            }
            if (!query.isEmpty()
                    && !contains(metadata.getName(), query)
                    && !contains(metadata.getId(), query)
                    && !contains(metadata.getDescription(), query)) {
                continue;
            }
            filteredMods.add(entry);
        }
        Comparator<ModEntry> comparator = sortById
                ? Comparator.comparing(entry -> entry.metadata().getId(), String.CASE_INSENSITIVE_ORDER)
                : Comparator.comparing(entry -> entry.metadata().getName(), String.CASE_INSENSITIVE_ORDER);
        filteredMods.sort(comparator);
        if (selectedModId == null || filteredMods.stream()
                .noneMatch(entry -> entry.metadata().getId().equals(selectedModId))) {
            selectedModId = filteredMods.isEmpty() ? null : filteredMods.get(0).metadata().getId();
        }
        clampScrollTargets();
        updateDetailButtons();
    }

    private static boolean contains(String value, String query) {
        return value != null && value.toLowerCase(Locale.ROOT).contains(query);
    }

    private static boolean isClientOnly(ModMetadata metadata) {
        return metadata.getEnvironment().toString().equalsIgnoreCase("client");
    }

    private static boolean isLibraryOrNested(ModEntry entry) {
        ModMetadata metadata = entry.metadata();
        String id = metadata.getId();
        String type = metadata.getType();
        return HIDDEN_IDS.contains(id)
                || id.startsWith("fabric-api-")
                || id.equals("fabric-language-kotlin")
                || entry.container().getContainingMod().isPresent()
                || "builtin".equalsIgnoreCase(type)
                || "library".equalsIgnoreCase(type)
                || hasLibraryBadge(metadata)
                || hasModMenuParent(metadata);
    }

    private static boolean hasLibraryBadge(ModMetadata metadata) {
        if (!metadata.containsCustomValue("modmenu")) {
            return false;
        }
        CustomValue modMenuValue = metadata.getCustomValue("modmenu");
        if (modMenuValue.getType() != CustomValue.CvType.OBJECT) {
            return false;
        }
        CustomValue badgesValue = modMenuValue.getAsObject().get("badges");
        if (badgesValue == null || badgesValue.getType() != CustomValue.CvType.ARRAY) {
            return false;
        }
        for (CustomValue badge : badgesValue.getAsArray()) {
            if (badge.getType() == CustomValue.CvType.STRING
                    && "library".equalsIgnoreCase(badge.getAsString())) {
                return true;
            }
        }
        return false;
    }

    private static boolean hasModMenuParent(ModMetadata metadata) {
        if (!metadata.containsCustomValue("modmenu")) {
            return false;
        }
        CustomValue modMenuValue = metadata.getCustomValue("modmenu");
        if (modMenuValue.getType() != CustomValue.CvType.OBJECT) {
            return false;
        }
        CustomValue parent = modMenuValue.getAsObject().get("parent");
        if (parent == null) {
            return false;
        }
        if (parent.getType() == CustomValue.CvType.STRING) {
            return !parent.getAsString().isBlank();
        }
        if (parent.getType() != CustomValue.CvType.OBJECT) {
            return false;
        }
        CustomValue parentId = parent.getAsObject().get("id");
        return parentId != null && parentId.getType() == CustomValue.CvType.STRING
                && !parentId.getAsString().isBlank();
    }

    private ModEntry selectedEntry() {
        if (selectedModId == null) {
            return null;
        }
        for (ModEntry entry : filteredMods) {
            if (entry.metadata().getId().equals(selectedModId)) {
                return entry;
            }
        }
        return null;
    }

    private void updateDetailButtons() {
        if (websiteButton == null || issuesButton == null) {
            return;
        }
        ModEntry selected = selectedEntry();
        Map<String, String> contacts = selected == null
                ? Map.of()
                : selected.metadata().getContact().asMap();
        websiteButton.visible = usableUrl(contacts.get("homepage"));
        issuesButton.visible = usableUrl(contacts.get("issues"));
        configButton.visible = selected != null
                && configFactories.containsKey(selected.metadata().getId());
        targetDetailScroll = 0;
        displayedDetailScroll = 0;
    }

    private static Map<String, ConfigScreenFactoryHandle> resolveConfigFactories() {
        Class<?> apiClass;
        Class<?> factoryClass;
        try {
            ClassLoader classLoader = InstalledModsScreen.class.getClassLoader();
            apiClass = Class.forName("com.terraformersmc.modmenu.api.ModMenuApi", false, classLoader);
            factoryClass = Class.forName(
                    "com.terraformersmc.modmenu.api.ConfigScreenFactory", false, classLoader);
        } catch (ClassNotFoundException error) {
            return Map.of();
        } catch (LinkageError error) {
            LOGGER.warn("Could not load the optional Mod Menu configuration API.", error);
            return Map.of();
        }

        try {
            Method ownFactoryGetter = apiClass.getMethod("getModConfigScreenFactory");
            Method providedFactoryGetter = apiClass.getMethod("getProvidedConfigScreenFactories");
            Method createMethod = factoryClass.getMethod("create", Screen.class);
            Map<String, ConfigScreenFactoryHandle> factories = new HashMap<>();
            for (EntrypointContainer<Object> container
                    : FabricLoader.getInstance().getEntrypointContainers("modmenu", Object.class)) {
                String providerId = container.getProvider().getMetadata().getId();
                try {
                    Object api = container.getEntrypoint();
                    if (!apiClass.isInstance(api)) {
                        continue;
                    }
                    Object ownFactory = ownFactoryGetter.invoke(api);
                    if (ownFactory != null) {
                        factories.putIfAbsent(providerId,
                                new ConfigScreenFactoryHandle(ownFactory, createMethod));
                    }
                    Object providedFactories = providedFactoryGetter.invoke(api);
                    if (providedFactories instanceof Map<?, ?> providedMap) {
                        for (Map.Entry<?, ?> entry : providedMap.entrySet()) {
                            if (entry.getKey() instanceof String modId && entry.getValue() != null) {
                                factories.putIfAbsent(modId,
                                        new ConfigScreenFactoryHandle(entry.getValue(), createMethod));
                            }
                        }
                    }
                } catch (ReflectiveOperationException | RuntimeException error) {
                    LOGGER.warn("Could not read Mod Menu configuration factories from '{}'.",
                            providerId, error);
                }
            }
            return Map.copyOf(factories);
        } catch (ReflectiveOperationException | RuntimeException error) {
            LOGGER.warn("Could not resolve optional Mod Menu configuration factories.", error);
            return Map.of();
        }
    }

    private void openConfigScreen() {
        ModEntry selected = selectedEntry();
        if (selected == null) {
            return;
        }
        String modId = selected.metadata().getId();
        ConfigScreenFactoryHandle handle = configFactories.get(modId);
        if (handle == null) {
            return;
        }
        try {
            Object screen = handle.createMethod().invoke(handle.factory(), this);
            if (screen instanceof Screen configScreen) {
                folderError = null;
                Minecraft.getInstance().setScreen(configScreen);
            } else {
                throw new IllegalStateException("The mod configuration factory did not return a screen.");
            }
        } catch (ReflectiveOperationException | RuntimeException error) {
            folderError = "Could not open settings for " + selected.metadata().getName() + ".";
            LOGGER.error("Could not open configuration screen for installed mod '{}'.", modId, error);
        }
    }

    private void openContact(String key) {
        ModEntry selected = selectedEntry();
        if (selected == null) {
            return;
        }
        String url = selected.metadata().getContact().asMap().get(key);
        if (!usableUrl(url)) {
            return;
        }
        openUrl(url, selected.metadata().getId());
    }

    private static boolean usableUrl(String url) {
        if (url == null || url.isBlank()) {
            return false;
        }
        try {
            String scheme = URI.create(url).getScheme();
            return "http".equalsIgnoreCase(scheme) || "https".equalsIgnoreCase(scheme);
        } catch (IllegalArgumentException ignored) {
            return false;
        }
    }

    private static void openUrl(String url, String modId) {
        try {
            Util.getPlatform().openUri(URI.create(url));
        } catch (RuntimeException error) {
            LOGGER.error("Could not open metadata link for installed mod '{}'.", modId, error);
        }
    }

    private void openModsFolder() {
        Path modsDirectory = Minecraft.getInstance().gameDirectory.toPath().resolve("mods");
        try {
            Files.createDirectories(modsDirectory);
            Util.getPlatform().openFile(modsDirectory.toFile());
            folderError = null;
        } catch (IOException | RuntimeException error) {
            folderError = "Could not open the mods folder.";
            LOGGER.error("Could not open the Minecraft mods directory '{}'.", modsDirectory, error);
        }
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        MenuScale.push(graphics, this.width, this.height);
        animateScroll();
        int menuMouseX = mappedMouseX(mouseX);
        int menuMouseY = mappedMouseY(mouseY);
        graphics.drawCenteredString(this.font, Component.literal("Mods"),
                this.width / 2, compactLayout ? 2 : 12, UiTheme.TEXT);
        graphics.drawString(this.font,
                Component.literal(folderError == null
                        ? "Showing " + filteredMods.size() + " mods | Bundled: 9 performance mods"
                        : folderError),
                contentLeft, listTop - 14, folderError == null ? UiTheme.TEXT_SECONDARY : UiTheme.DANGER);

        int listRight = contentLeft + listWidth;
        graphics.fill(contentLeft, listTop, listRight, listBottom, UiTheme.PANEL);
        graphics.fill(detailLeft, listTop, detailLeft + detailWidth, listBottom, UiTheme.PANEL);
        renderModList(graphics, menuMouseX, menuMouseY);
        renderDetails(graphics, menuMouseX, menuMouseY);
        drawScrollbar(graphics, contentLeft + listWidth - 4, listTop, listBottom,
                filteredMods.size() * ROW_HEIGHT, visibleListHeight, displayedListScroll);
        drawScrollbar(graphics, detailLeft + detailWidth - 4, detailContentTop, listBottom,
                detailContentHeight, listBottom - detailContentTop, displayedDetailScroll);
        super.render(graphics, menuMouseX, menuMouseY, delta);
        drawFilterIcon(graphics);
        if (filterMenuOpen) {
            renderFilterMenu(graphics, menuMouseX, menuMouseY);
        }
        graphics.drawString(this.font, Component.literal("Minecraft " + SharedConstants.getCurrentVersion().name()),
                8, this.height - 16, UiTheme.TEXT_SECONDARY);
        MenuScale.pop(graphics);
    }

    private void renderModList(GuiGraphics graphics, int mouseX, int mouseY) {
        graphics.enableScissor(contentLeft, listTop, contentLeft + listWidth, listBottom);
        int first = Math.max(0, (int) (displayedListScroll / ROW_HEIGHT));
        int last = Math.min(filteredMods.size(),
                (int) Math.ceil((displayedListScroll + visibleListHeight) / ROW_HEIGHT));
        for (int index = first; index < last; index++) {
            ModEntry entry = filteredMods.get(index);
            int rowY = listTop + index * ROW_HEIGHT - (int) displayedListScroll;
            int rowRight = contentLeft + listWidth - 6;
            boolean selected = entry.metadata().getId().equals(selectedModId);
            boolean hovered = mouseX >= contentLeft && mouseX < rowRight
                    && mouseY >= rowY && mouseY < rowY + ROW_HEIGHT;
            if (selected || hovered) {
                graphics.fill(contentLeft + 1, rowY + 1, rowRight, rowY + ROW_HEIGHT - 1,
                        selected ? UiTheme.CARD_HOVER : UiTheme.CARD);
            }
            if (selected) {
                graphics.renderOutline(contentLeft + 1, rowY + 1, rowRight - contentLeft - 1,
                        ROW_HEIGHT - 2, UiTheme.ACCENT);
            }
            drawModIcon(graphics, entry, contentLeft + 7, rowY + 8);

            int textLeft = contentLeft + ICON_SIZE + 14;
            int textWidth = Math.max(1, rowRight - textLeft - 2);
            int nameWidth = Math.max(1, textWidth - badgeWidth(entry));
            String name = clampText(this.font, entry.metadata().getName(), nameWidth);
            graphics.drawString(this.font, Component.literal(name), textLeft, rowY + 7, UiTheme.TEXT);
            drawBadges(graphics, entry, rowRight - 4, rowY + 7);
            List<String> description = wrapPlainText(this.font, entry.metadata().getDescription(),
                    textWidth, 2);
            int descriptionY = rowY + 22;
            for (String line : description) {
                graphics.drawString(this.font, Component.literal(line), textLeft, descriptionY, UiTheme.TEXT_SECONDARY);
                descriptionY += this.font.lineHeight;
            }
            if (hovered) {
                List<String> fullDescription = wrapPlainText(
                        this.font, entry.metadata().getDescription(), textWidth, 0);
                if (fullDescription.size() > description.size()
                        || description.stream().anyMatch(line -> line.endsWith("..."))) {
                    graphics.setTooltipForNextFrame(
                            Component.literal(entry.metadata().getDescription()), mouseX, mouseY);
                }
            }
        }
        graphics.disableScissor();
    }

    private void drawBadges(GuiGraphics graphics, ModEntry entry, int right, int y) {
        List<String> badges = badges(entry);
        int cursor = right;
        for (int index = badges.size() - 1; index >= 0; index--) {
            String badge = badges.get(index);
            int width = this.font.width(badge) + 6;
            cursor -= width;
            graphics.fill(cursor, y - 1, cursor + width, y + this.font.lineHeight, UiTheme.CARD_HOVER);
            graphics.drawString(this.font, Component.literal(badge), cursor + 3, y, UiTheme.TEXT_SECONDARY);
            cursor -= 3;
        }
    }

    private int badgeWidth(ModEntry entry) {
        int width = 0;
        List<String> badges = badges(entry);
        for (String badge : badges) {
            width += this.font.width(badge) + 9;
        }
        return width;
    }

    private static List<String> badges(ModEntry entry) {
        List<String> badges = new ArrayList<>(2);
        if (BUNDLED_MOD_IDS.contains(entry.metadata().getId())) {
            badges.add("Bundled");
        }
        if (isClientOnly(entry.metadata())) {
            badges.add("Client");
        }
        if (isLibraryOrNested(entry)) {
            badges.add("Library");
        }
        return badges;
    }

    private void renderDetails(GuiGraphics graphics, int mouseX, int mouseY) {
        renderedLinkHits.clear();
        ModEntry selected = selectedEntry();
        if (selected == null) {
            graphics.drawCenteredString(this.font, Component.literal("Select a mod to view details"),
                    detailLeft + detailWidth / 2, listTop + 12, UiTheme.TEXT_SECONDARY);
            detailContentHeight = 0;
            return;
        }

        drawModIcon(graphics, selected, detailLeft + 7, listTop + 8);
        int headerTextLeft = detailLeft + ICON_SIZE + 14;
        int headerWidth = Math.max(1, detailWidth - ICON_SIZE - 24 - badgeWidth(selected));
        drawBadges(graphics, selected, detailLeft + detailWidth - 6, listTop + 8);
        graphics.drawString(this.font, Component.literal(clampText(
                this.font, selected.metadata().getName(), headerWidth)),
                headerTextLeft, listTop + 8, UiTheme.TEXT);
        graphics.drawString(this.font, Component.literal("v" + selected.metadata().getVersion().getFriendlyString()),
                headerTextLeft, listTop + 23, UiTheme.TEXT_SECONDARY);
        String authors = people(selected.metadata().getAuthors().stream()
                .map(person -> person.getName()).toList());
        graphics.drawString(this.font, Component.literal(clampText(this.font,
                "By " + authors, headerWidth)), headerTextLeft, listTop + 38, UiTheme.TEXT_SECONDARY);

        graphics.enableScissor(detailLeft, detailContentTop, detailLeft + detailWidth, listBottom);
        int textLeft = detailLeft + 6;
        int textWidth = Math.max(1, detailWidth - 16);
        int y = detailContentTop - (int) displayedDetailScroll;
        for (DetailItem item : detailItems(selected)) {
            if (item.heading()) {
                y += 5;
                graphics.drawString(this.font, Component.literal(item.text()), textLeft, y, UiTheme.TEXT);
                y += this.font.lineHeight + 2;
                continue;
            }
            List<String> lines = wrapPlainText(this.font, item.text(), textWidth, 0);
            for (String line : lines) {
                int lineWidth = this.font.width(line);
                int color = item.url() == null ? UiTheme.TEXT_SECONDARY : UiTheme.ACCENT;
                graphics.drawString(this.font, Component.literal(line), textLeft, y, color);
                if (item.url() != null) {
                    if (mouseX >= textLeft && mouseX < textLeft + lineWidth
                            && mouseY >= y && mouseY < y + this.font.lineHeight) {
                        graphics.fill(textLeft, y + this.font.lineHeight - 1,
                                textLeft + lineWidth, y + this.font.lineHeight, color);
                    }
                    renderedLinkHits.add(new LinkHit(textLeft, y, lineWidth, this.font.lineHeight, item.url()));
                }
                y += this.font.lineHeight + 2;
            }
            y += 2;
        }
        graphics.disableScissor();
        detailContentHeight = Math.max(0, y + displayedDetailScroll - detailContentTop);
        clampScrollTargets();
    }

    private List<DetailItem> detailItems(ModEntry entry) {
        ModMetadata metadata = entry.metadata();
        List<DetailItem> items = new ArrayList<>();
        items.add(new DetailItem(metadata.getDescription(), null, false));
        items.add(new DetailItem("Links", null, true));
        Map<String, String> contacts = metadata.getContact().asMap();
        addContact(items, contacts, "Source", "sources");
        addContact(items, contacts, "Website", "homepage");
        addContact(items, contacts, "Issues", "issues");
        addContact(items, contacts, "Modrinth", "modrinth");
        addContact(items, contacts, "CurseForge", "curseforge");
        addContact(items, contacts, "Discord", "discord");
        for (Map.Entry<String, String> contact : contacts.entrySet()) {
            if (!List.of("sources", "homepage", "issues", "modrinth", "curseforge", "discord")
                    .contains(contact.getKey()) && usableUrl(contact.getValue())) {
                items.add(new DetailItem(contact.getKey() + ": " + contact.getValue(),
                        contact.getValue(), false));
            }
        }
        items.add(new DetailItem("License", null, true));
        items.add(new DetailItem(String.join(", ", metadata.getLicense()), null, false));
        if ("tansclient".equals(metadata.getId())) {
            java.util.List<BundledPerformanceMods.Entry> bundled = BundledPerformanceMods.list();
            items.add(new DetailItem("Included performance mods (" + bundled.size() + ")", null, true));
            for (BundledPerformanceMods.Entry bundledEntry : bundled) {
                items.add(new DetailItem(bundledEntry.name() + " " + bundledEntry.version()
                        + " — " + bundledEntry.category() + " — "
                        + (bundledEntry.loaded() ? "Loaded" : "Failed"), null, false));
            }
            items.add(new DetailItem(
                    "These are bundled with HTR Client and update with it. They cannot be removed one by one.",
                    null,
                    false));
        }
        items.add(new DetailItem("Credits", null, true));
        items.add(new DetailItem("Authors: " + people(metadata.getAuthors().stream()
                .map(person -> person.getName()).toList()), null, false));
        items.add(new DetailItem("Contributors: " + people(metadata.getContributors().stream()
                .map(person -> person.getName()).toList()), null, false));
        return items;
    }

    private static void addContact(
            List<DetailItem> items,
            Map<String, String> contacts,
            String label,
            String key
    ) {
        String url = contacts.get(key);
        if (usableUrl(url)) {
            items.add(new DetailItem(label + ": " + url, url, false));
        }
    }

    private static String people(List<String> names) {
        return names.isEmpty() ? "Not listed" : String.join(", ", names);
    }

    private static Path findIconPath(ModContainer container, ModMetadata metadata) {
        try {
            return metadata.getIconPath(128).flatMap(container::findPath).orElse(null);
        } catch (RuntimeException error) {
            LOGGER.warn("Could not resolve icon path for installed mod '{}'; using fallback.",
                    metadata.getId(), error);
            return null;
        }
    }

    private void drawModIcon(GuiGraphics graphics, ModEntry entry, int left, int top) {
        requestIcon(entry);
        TextureInfo texture = ICON_TEXTURES.get(entry.metadata().getId());
        if (texture != null) {
            graphics.blit(RenderPipelines.GUI_TEXTURED, texture.id(), left, top,
                    ICON_SIZE, ICON_SIZE, 0, 0, ICON_TEXTURE_SIZE, ICON_TEXTURE_SIZE,
                    texture.width(), texture.height());
            return;
        }
        graphics.fill(left, top, left + ICON_SIZE, top + ICON_SIZE, UiTheme.CARD_HOVER);
        graphics.renderOutline(left, top, ICON_SIZE, ICON_SIZE, UiTheme.BORDER);
        String name = entry.metadata().getName();
        String initial = name.isBlank() ? "?" : name.substring(0, 1).toUpperCase(Locale.ROOT);
        graphics.drawCenteredString(this.font, Component.literal(initial),
                left + ICON_SIZE / 2, top + (ICON_SIZE - this.font.lineHeight) / 2, UiTheme.TEXT);
    }

    private void requestIcon(ModEntry entry) {
        String modId = entry.metadata().getId();
        if (entry.iconPath() == null || ICON_TEXTURES.containsKey(modId)
                || FAILED_ICONS.contains(modId) || !REQUESTED_ICONS.add(modId)) {
            return;
        }
        LoadingTracker.record("Loading assets", "Mod icon: " + modId);
        Minecraft client = Minecraft.getInstance();
        CompletableFuture.supplyAsync(() -> {
            try {
                return readNormalizedIcon(entry.iconPath());
            } catch (IOException | RuntimeException error) {
                throw new CompletionException(error);
            }
        }).whenComplete((image, failure) -> {
            if (failure != null) {
                client.execute(() -> {
                    REQUESTED_ICONS.remove(modId);
                    FAILED_ICONS.add(modId);
                    LOGGER.warn("Could not read icon for installed mod '{}'; using fallback.", modId, failure);
                });
                return;
            }
            client.execute(() -> {
                REQUESTED_ICONS.remove(modId);
                Identifier textureId = Identifier.fromNamespaceAndPath("tansclient", "installed-mods/" + modId);
                try {
                    client.getTextureManager().register(textureId,
                            new DynamicTexture(() -> "HTR installed mod icon: " + modId, image));
                    ICON_TEXTURES.put(modId,
                            new TextureInfo(textureId, ICON_TEXTURE_SIZE, ICON_TEXTURE_SIZE));
                } catch (RuntimeException error) {
                    image.close();
                    FAILED_ICONS.add(modId);
                    LOGGER.warn("Could not register icon for installed mod '{}'; using fallback.", modId, error);
                }
            });
        });
    }

    private static NativeImage readNormalizedIcon(Path path) throws IOException {
        try (InputStream input = Files.newInputStream(path)) {
            NativeImage source = NativeImage.read(input);
            try {
                int sourceWidth = source.getWidth();
                int sourceHeight = source.getHeight();
                if (sourceWidth <= 0 || sourceHeight <= 0
                        || sourceWidth > 4096 || sourceHeight > 4096
                        || (long) sourceWidth * sourceHeight > 16_777_216L) {
                    throw new IOException("Mod icon dimensions are outside the supported range.");
                }

                double scale = Math.min(
                        (double) ICON_TEXTURE_SIZE / sourceWidth,
                        (double) ICON_TEXTURE_SIZE / sourceHeight);
                int drawWidth = Math.max(1, (int) Math.round(sourceWidth * scale));
                int drawHeight = Math.max(1, (int) Math.round(sourceHeight * scale));
                int offsetX = (ICON_TEXTURE_SIZE - drawWidth) / 2;
                int offsetY = (ICON_TEXTURE_SIZE - drawHeight) / 2;
                NativeImage normalized = new NativeImage(ICON_TEXTURE_SIZE, ICON_TEXTURE_SIZE, true);
                try {
                    for (int y = 0; y < drawHeight; y++) {
                        int sourceY = Math.min(sourceHeight - 1, y * sourceHeight / drawHeight);
                        for (int x = 0; x < drawWidth; x++) {
                            int sourceX = Math.min(sourceWidth - 1, x * sourceWidth / drawWidth);
                            normalized.setPixel(offsetX + x, offsetY + y,
                                    source.getPixel(sourceX, sourceY));
                        }
                    }
                    return normalized;
                } catch (RuntimeException error) {
                    normalized.close();
                    throw error;
                }
            } finally {
                source.close();
            }
        }
    }

    private void drawScrollbar(
            GuiGraphics graphics,
            int x,
            int top,
            int bottom,
            double contentHeight,
            int viewportHeight,
            double scroll
    ) {
        if (contentHeight <= viewportHeight || viewportHeight <= 0) {
            return;
        }
        graphics.fill(x, top, x + 3, bottom, UiTheme.BORDER);
        int handleHeight = Math.max(12, (int) (viewportHeight * viewportHeight / contentHeight));
        int trackHeight = bottom - top;
        int maxScroll = Math.max(1, (int) contentHeight - viewportHeight);
        int handleTop = top + (int) ((trackHeight - handleHeight) * scroll / maxScroll);
        graphics.fill(x, handleTop, x + 3, handleTop + handleHeight, UiTheme.TEXT_MUTED);
    }

    private void drawFilterIcon(GuiGraphics graphics) {
        int left = filterButton.getX();
        int top = filterButton.getY();
        int center = left + filterButton.getWidth() / 2;
        int color = UiTheme.TEXT;
        graphics.fill(center - 6, top + 5, center + 7, top + 6, color);
        graphics.fill(center - 4, top + 7, center + 5, top + 8, color);
        graphics.fill(center - 2, top + 9, center + 3, top + 10, color);
        graphics.fill(center - 1, top + 11, center + 2, top + 12, color);
        graphics.fill(center, top + 12, center + 1, top + 16, color);
    }

    private void renderFilterMenu(GuiGraphics graphics, int mouseX, int mouseY) {
        int rowHeight = 20;
        filterPopupWidth = Math.min(180, Math.max(120, this.width - 16));
        filterPopupLeft = Math.max(8, Math.min(filterButton.getX(), this.width - filterPopupWidth - 8));
        filterPopupTop = filterButton.getY() + filterButton.getHeight() + 2;
        int height = rowHeight * 3 + 4;
        graphics.fill(filterPopupLeft, filterPopupTop,
                filterPopupLeft + filterPopupWidth, filterPopupTop + height, UiTheme.PANEL);
        graphics.renderOutline(filterPopupLeft, filterPopupTop, filterPopupWidth, height, UiTheme.BORDER);
        drawFilterOption(graphics, mouseX, mouseY, 0, "Show libraries", showLibraries);
        drawFilterOption(graphics, mouseX, mouseY, 1, "Client-only", clientOnly);
        drawFilterOption(graphics, mouseX, mouseY, 2, "Sort by ID", sortById);
    }

    private void drawFilterOption(
            GuiGraphics graphics,
            int mouseX,
            int mouseY,
            int index,
            String label,
            boolean enabled
    ) {
        int y = filterPopupTop + 2 + index * 20;
        boolean hovered = mouseX >= filterPopupLeft && mouseX < filterPopupLeft + filterPopupWidth
                && mouseY >= y && mouseY < y + 20;
        if (hovered) {
            graphics.fill(filterPopupLeft + 1, y, filterPopupLeft + filterPopupWidth - 1, y + 20,
                    UiTheme.CARD_HOVER);
        }
        graphics.drawString(this.font, Component.literal((enabled ? "[x] " : "[ ] ") + label),
                filterPopupLeft + 7, y + 6, UiTheme.TEXT);
    }

    private void animateScroll() {
        long now = System.nanoTime();
        double elapsed = lastFrameNanos == 0 ? 1.0 / 60.0
                : Math.min(0.05, (now - lastFrameNanos) / 1_000_000_000.0);
        lastFrameNanos = now;
        double blend = 1.0 - Math.exp(-16.0 * elapsed);
        displayedListScroll += (targetListScroll - displayedListScroll) * blend;
        displayedDetailScroll += (targetDetailScroll - displayedDetailScroll) * blend;
        if (Math.abs(targetListScroll - displayedListScroll) < 0.1) {
            displayedListScroll = targetListScroll;
        }
        if (Math.abs(targetDetailScroll - displayedDetailScroll) < 0.1) {
            displayedDetailScroll = targetDetailScroll;
        }
    }

    private void clampScrollTargets() {
        int listMax = Math.max(0, filteredMods.size() * ROW_HEIGHT - visibleListHeight);
        targetListScroll = Math.max(0, Math.min(targetListScroll, listMax));
        double detailViewport = Math.max(0, listBottom - detailContentTop);
        targetDetailScroll = Math.max(0, Math.min(targetDetailScroll,
                Math.max(0, detailContentHeight - detailViewport)));
    }

    private static String clampText(Font font, String text, int maxWidth) {
        if (maxWidth <= 0) {
            return "";
        }
        if (font.width(text) <= maxWidth) {
            return text;
        }
        String shortened = text;
        while (!shortened.isEmpty() && font.width(shortened + "...") > maxWidth) {
            shortened = shortened.substring(0, shortened.length() - 1);
        }
        return shortened + "...";
    }

    private static List<String> wrapPlainText(Font font, String text, int maxWidth, int maxLines) {
        List<String> lines = new ArrayList<>();
        if (text == null || text.isBlank() || maxWidth <= 0) {
            return lines;
        }
        StringBuilder line = new StringBuilder();
        String[] words = text.trim().split("\\s+");
        for (int index = 0; index < words.length; index++) {
            String word = words[index];
            String candidate = line.isEmpty() ? word : line + " " + word;
            if (font.width(candidate) <= maxWidth) {
                line.setLength(0);
                line.append(candidate);
                continue;
            }
            if (maxLines > 0 && lines.size() == maxLines - 1) {
                lines.add(clampText(font, candidate, maxWidth));
                return lines;
            }
            if (!line.isEmpty()) {
                lines.add(line.toString());
                line.setLength(0);
            }
            if (font.width(word) > maxWidth) {
                lines.add(clampText(font, word, maxWidth));
            } else {
                line.append(word);
            }
        }
        if (!line.isEmpty()) {
            if (maxLines > 0 && lines.size() == maxLines) {
                lines.set(lines.size() - 1, clampText(font, lines.get(lines.size() - 1), maxWidth));
            } else {
                lines.add(line.toString());
            }
        }
        if (maxLines > 0 && lines.size() > maxLines) {
            lines.subList(maxLines, lines.size()).clear();
        }
        return lines;
    }

    @Override
    protected boolean handleMouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double mouseX = event.x();
        double mouseY = event.y();
        if (filterMenuOpen) {
            if (event.button() == 0 && mouseX >= filterPopupLeft
                    && mouseX < filterPopupLeft + filterPopupWidth
                    && mouseY >= filterPopupTop && mouseY < filterPopupTop + 64) {
                int option = (int) ((mouseY - filterPopupTop - 2) / 20);
                if (option == 0) {
                    showLibraries = !showLibraries;
                } else if (option == 1) {
                    clientOnly = !clientOnly;
                } else if (option == 2) {
                    sortById = !sortById;
                }
                targetListScroll = 0;
                displayedListScroll = 0;
                refreshMods();
                return true;
            }
            filterMenuOpen = false;
        }
        if (event.button() == 0 && mouseY >= listTop && mouseY < listBottom) {
            int listScrollbarX = contentLeft + listWidth - 4;
            if (mouseX >= listScrollbarX && mouseX < listScrollbarX + 4) {
                draggingListScrollbar = true;
                setListScrollFromMouse(mouseY);
                return true;
            }
            if (mouseX >= contentLeft && mouseX < contentLeft + listWidth - 4) {
                int index = (int) ((mouseY - listTop + displayedListScroll) / ROW_HEIGHT);
                if (index >= 0 && index < filteredMods.size()) {
                    selectedModId = filteredMods.get(index).metadata().getId();
                    targetDetailScroll = 0;
                    displayedDetailScroll = 0;
                    updateDetailButtons();
                    return true;
                }
            }
        }
        if (event.button() == 0 && mouseX >= detailLeft && mouseX < detailLeft + detailWidth
                && mouseY >= detailContentTop && mouseY < listBottom
                && mouseX >= detailLeft + detailWidth - 4) {
            draggingDetailScrollbar = true;
            setDetailScrollFromMouse(mouseY);
            return true;
        }
        if (event.button() == 0) {
            for (LinkHit hit : renderedLinkHits) {
                if (mouseX >= hit.left() && mouseX <= hit.left() + hit.width()
                        && mouseY >= hit.top() && mouseY < hit.top() + hit.height()) {
                    ModEntry selected = selectedEntry();
                    openUrl(hit.url(), selected == null ? "unknown" : selected.metadata().getId());
                    return true;
                }
            }
        }
        return super.handleMouseClicked(event, doubleClick);
    }

    @Override
    protected boolean handleMouseDragged(MouseButtonEvent event, double deltaX, double deltaY) {
        if (draggingListScrollbar) {
            setListScrollFromMouse(event.y());
            return true;
        }
        if (draggingDetailScrollbar) {
            setDetailScrollFromMouse(event.y());
            return true;
        }
        return super.handleMouseDragged(event, deltaX, deltaY);
    }

    @Override
    protected boolean handleMouseReleased(MouseButtonEvent event) {
        draggingListScrollbar = false;
        draggingDetailScrollbar = false;
        return super.handleMouseReleased(event);
    }

    private void setListScrollFromMouse(double mouseY) {
        int viewport = Math.max(1, visibleListHeight);
        int maxScroll = Math.max(0, filteredMods.size() * ROW_HEIGHT - viewport);
        targetListScroll = Math.max(0, Math.min(maxScroll,
                (mouseY - listTop) / viewport * maxScroll));
    }

    private void setDetailScrollFromMouse(double mouseY) {
        int viewport = Math.max(1, listBottom - detailContentTop);
        double maxScroll = Math.max(0, detailContentHeight - viewport);
        targetDetailScroll = Math.max(0, Math.min(maxScroll,
                (mouseY - detailContentTop) / viewport * maxScroll));
    }

    @Override
    protected boolean handleMouseScrolled(
            double mouseX,
            double mouseY,
            double horizontalAmount,
            double verticalAmount
    ) {
        double amount = -verticalAmount * ROW_HEIGHT * 2;
        if (mouseX >= contentLeft && mouseX < contentLeft + listWidth
                && mouseY >= listTop && mouseY < listBottom) {
            targetListScroll += amount;
            clampScrollTargets();
            return true;
        }
        if (mouseX >= detailLeft && mouseX < detailLeft + detailWidth
                && mouseY >= detailContentTop && mouseY < listBottom) {
            targetDetailScroll += amount;
            clampScrollTargets();
            return true;
        }
        return super.handleMouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
    }

    @Override
    public void onClose() {
        Minecraft.getInstance().setScreen(parent);
    }

    @Override
    public void removed() {
        super.removed();
        Minecraft client = Minecraft.getInstance();
        for (TextureInfo texture : ICON_TEXTURES.values()) {
            client.getTextureManager().release(texture.id());
        }
        ICON_TEXTURES.clear();
        REQUESTED_ICONS.clear();
    }

    private record ModEntry(ModContainer container, ModMetadata metadata, Path iconPath) {
        private ModEntry(ModContainer container) {
            this(container, container.getMetadata(), findIconPath(container, container.getMetadata()));
        }
    }

    private record TextureInfo(Identifier id, int width, int height) {}

    private record ConfigScreenFactoryHandle(Object factory, Method createMethod) {}

    private record DetailItem(String text, String url, boolean heading) {}

    private record LinkHit(int left, int top, int width, int height, String url) {}
}
