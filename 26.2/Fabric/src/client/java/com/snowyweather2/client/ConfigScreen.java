package com.snowyweather2.client;

import com.snowyweather2.Config;
import com.snowyweather2.SnowyWeather2;
import java.util.List;
import java.util.Locale;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;
import java.util.function.DoubleSupplier;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.NarratorStatus;
import net.minecraft.client.Options;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.OptionsList;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarratableEntry;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.OptionsSubScreen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;

/**
 * The configuration screen of the mod, opened from the mods list through Mod Menu. It is built
 * exactly like the vanilla option screens: a scrollable list of vanilla sized option buttons in
 * two columns, one section title per group of settings with the vanilla spacing around it,
 * subsection titles inside the gameplay section that sit closer to the section above them, and
 * a Done button below.
 *
 * <p>Every setting is a button that shows its name and its current value, the same way the
 * vanilla video settings do, and the ice type setting shows the block it freezes water into
 * as a small three dimensional block in an empty slot right next to it.</p>
 *
 * <p>Values are applied to the running game as soon as they change and are written to the config
 * file when the screen is closed.</p>
 */
public final class ConfigScreen extends OptionsSubScreen {
    /** Translation prefix of the title, the labels, the values and the tooltips of this screen. */
    private static final String LANG_PREFIX = "snowy_weather_2.configuration.";

    /** The size of one option button, the same as in the vanilla option screens. */
    private static final int OPTION_WIDTH = Button.DEFAULT_WIDTH;
    private static final int OPTION_HEIGHT = Button.DEFAULT_HEIGHT;
    /** The width of a row of the option list, for settings whose name does not fit in half. */
    private static final int ROW_WIDTH = 310;
    /** An empty vanilla slot: 16 pixels of item plus the 1 pixel border of the slot. */
    private static final int SLOT_SIZE = 18;

    /** Whether a setting was changed and still has to be written to the config file. */
    private boolean dirty;

    /** The list of settings, built with the closer spacing of the subsection titles. */
    private ConfigOptionsList configList;

    public ConfigScreen(Screen parent) {
        super(parent, Minecraft.getInstance().options, Component.translatable(LANG_PREFIX + "title"));
    }

    /**
     * Builds the list of settings with {@link ConfigOptionsList}, so that the titles of the
     * subsections of the gameplay section can sit closer to the section above them than the
     * vanilla section titles do.
     */
    @Override
    @SuppressWarnings("unchecked")
    protected void addContents() {
        this.configList = new ConfigOptionsList(this.minecraft, this.width, this);
        this.list = this.layout.addToContents(this.configList);
        this.addOptions();
        if (this.list.findOption(this.options.narrator()) instanceof CycleButton<?> cycleButton) {
            this.narratorButton = (CycleButton<NarratorStatus>) cycleButton;
            this.narratorButton.active = this.minecraft.getNarrator().isActive();
        }
    }

    /**
     * Adds the two sections of settings, two settings per row like the vanilla options. The
     * gameplay section starts with the two settings with the long names, then the subsections
     * "Snow" and "Ice".
     */
    @Override
    protected void addOptions() {
        this.addSection("weather", List.<AbstractWidget>of(
                intSlider("snowLayers", 0, 8, () -> Config.snowLayers, value -> Config.snowLayers = value),
                toggle("snowBlocks", () -> Config.snowBlocks, value -> Config.snowBlocks = value),
                cycle("accumulationSpeed", Config.accumulationSpeed,
                        value -> Config.accumulationSpeed = value, Config.AccumulationSpeed.values()),
                decimalSlider("temperatureAdjustment", -2.0D, 0.14D,
                        () -> Config.temperatureAdjustment, value -> Config.temperatureAdjustment = value),
                toggle("thundersnow", () -> Config.thundersnow, value -> Config.thundersnow = value)));

        this.list.addHeader(sectionOf("gameplay"));
        // The two settings with the long names get a row of their own, as their names with
        // the value do not fit into a half wide button.
        this.list.addSmall(wideToggle("snowyVegetation", () -> Config.snowyVegetation,
                value -> Config.snowyVegetation = value), null);
        this.list.addSmall(wideToggle("snowyMobVariants", () -> Config.snowyMobVariants,
                value -> Config.snowyMobVariants = value), null);

        this.configList.addSubsectionHeader(subsectionOf("snow"));
        this.list.addSmall(List.<AbstractWidget>of(
                toggle("snowSlowdown", () -> Config.snowSlowdown, value -> Config.snowSlowdown = value),
                decimalSlider("snowSlowdownStrength", 0.0D, 1.0D,
                        () -> Config.snowSlowdownStrength, value -> Config.snowSlowdownStrength = value),
                intSlider("snowSlowdownMinLayers", 1, 8, () -> Config.snowSlowdownMinLayers,
                        value -> Config.snowSlowdownMinLayers = value)));

        this.configList.addSubsectionHeader(subsectionOf("ice"));
        this.list.addSmall(List.<AbstractWidget>of(
                toggle("freezeWater", () -> Config.freezeWater, value -> Config.freezeWater = value),
                cycle("freezeSpeed", Config.freezeSpeed, value -> Config.freezeSpeed = value,
                        Config.FreezeSpeed.values()),
                cycle("iceType", Config.iceType, value -> Config.iceType = value, Config.IceType.values()),
                new IcePreview()));
    }

    /** Adds the title of one section and its settings to the scrollable list of the screen. */
    private void addSection(String key, List<AbstractWidget> widgets) {
        this.list.addHeader(sectionOf(key));
        this.list.addSmall(widgets);
    }

    /**
     * The list of settings of this screen. It only exists so that the titles of the subsections
     * of the gameplay section can be added with less space above them than the vanilla section
     * titles of {@link OptionsList#addHeader} always use.
     */
    private static final class ConfigOptionsList extends OptionsList {
        /** The screen the list belongs to, needed to place the titles of the subsections. */
        private final Screen screen;

        private ConfigOptionsList(Minecraft minecraft, int width, OptionsSubScreen screen) {
            super(minecraft, width, screen);
            this.screen = screen;
        }

        /** Adds the title of a subsection with only a small gap above it. */
        private void addSubsectionHeader(Component text) {
            int lineHeight = 9;
            int paddingTop = this.children().isEmpty() ? 0 : 4;
            this.addEntry(new SubsectionEntry(this.screen, text, paddingTop), paddingTop + lineHeight + 4);
        }

        /**
         * The title of a subsection: the same small left aligned line as a vanilla section title,
         * but with a gap of only a few pixels above it instead of the full section spacing.
         */
        private final class SubsectionEntry extends AbstractEntry {
            /** The screen this entry belongs to, the same as in the vanilla title. */
            private final Screen screen;
            /** How far the title sits below the top of its row, the space above the text. */
            private final int paddingTop;
            private final StringWidget widget;

            private SubsectionEntry(Screen screen, Component text, int paddingTop) {
                this.screen = screen;
                this.paddingTop = paddingTop;
                this.widget = new StringWidget(text, screen.getFont());
            }

            @Override
            public void extractContent(GuiGraphicsExtractor graphics, int mouseX, int mouseY, boolean hovered,
                    float partialTick) {
                this.widget.setPosition(this.screen.width / 2 - 155, this.getContentY() + this.paddingTop);
                this.widget.extractRenderState(graphics, mouseX, mouseY, partialTick);
            }

            @Override
            public List<? extends GuiEventListener> children() {
                return List.of(this.widget);
            }

            @Override
            public List<? extends NarratableEntry> narratables() {
                return List.of(this.widget);
            }
        }
    }

    /** Writes the changed settings to the config file and goes back to the mods list. */
    @Override
    public void onClose() {
        if (this.dirty) {
            Config.save();
            SnowyWeather2.onConfigChanged();
        }
        super.onClose();
    }

    /** A setting that is switched on or off. */
    private AbstractWidget toggle(String key, BooleanSupplier value, Consumer<Boolean> setter) {
        return toggle(key, value, setter, OPTION_WIDTH);
    }

    /** A setting that is switched on or off, on a button of the given width. */
    private AbstractWidget toggle(String key, BooleanSupplier value, Consumer<Boolean> setter,
            int width) {
        return CycleButton.onOffBuilder(value.getAsBoolean())
                .withTooltip(current -> Tooltip.create(tooltipOf(key)))
                .create(0, 0, width, OPTION_HEIGHT, labelOf(key), (button, newValue) -> {
                    setter.accept(newValue);
                    this.dirty = true;
                });
    }

    /** A setting that is switched on or off, on a row of its own across the whole list. */
    private AbstractWidget wideToggle(String key, BooleanSupplier value,
            Consumer<Boolean> setter) {
        return toggle(key, value, setter, ROW_WIDTH);
    }

    /** A setting that cycles through the constants of an enum. */
    private <T extends Enum<T>> AbstractWidget cycle(String key, T current, Consumer<T> setter, T[] constants) {
        return CycleButton.<T>builder(ConfigScreen::nameOf, current)
                .withValues(constants)
                .withTooltip(value -> Tooltip.create(tooltipOf(key)))
                .create(0, 0, OPTION_WIDTH, OPTION_HEIGHT, labelOf(key), (button, newValue) -> {
                    setter.accept(newValue);
                    this.dirty = true;
                });
    }

    /** A whole number setting that is dragged along a slider of its own range. */
    private AbstractWidget intSlider(String key, int min, int max, IntSupplier value, IntConsumer setter) {
        return new ConfigSlider(labelOf(key), min, max, value.getAsInt(), 1.0D,
                current -> setter.accept((int) Math.round(current)));
    }

    /** A decimal setting that is dragged along a slider stepping in hundreds. */
    private AbstractWidget decimalSlider(String key, double min, double max, DoubleSupplier value,
            DoubleConsumer setter) {
        return new ConfigSlider(labelOf(key), min, max, value.getAsDouble(), 0.01D,
                current -> setter.accept(Math.round(current * 100.0D) / 100.0D));
    }

    private static Component sectionOf(String key) {
        return Component.translatable(LANG_PREFIX + "section." + key);
    }

    private static Component subsectionOf(String key) {
        return Component.translatable(LANG_PREFIX + "subsection." + key);
    }

    private static Component labelOf(String key) {
        return Component.translatable(LANG_PREFIX + key);
    }

    private static Component tooltipOf(String key) {
        return Component.translatable(LANG_PREFIX + key + ".tooltip");
    }

    /** @return the name of an enum value of a setting, translated where possible */
    private static Component nameOf(Enum<?> value) {
        return value instanceof Config.TranslatableEnum translatable
                ? translatable.getTranslatedName()
                : Component.literal(value.name());
    }

    /**
     * A slider of the configured range that hands every value it is dragged to over to the
     * config setting it edits, so a change takes effect while it is being made. It shows its
     * name in front of the value, like a vanilla option slider does.
     */
    private final class ConfigSlider extends AbstractSliderButton {
        private final Component label;
        private final double min;
        private final double max;
        private final double step;
        private final Consumer<Double> onValueChanged;

        private ConfigSlider(Component label, double min, double max, double current, double step,
                Consumer<Double> onValueChanged) {
            super(0, 0, OPTION_WIDTH, OPTION_HEIGHT, Component.empty(), (current - min) / (max - min));
            this.label = label;
            this.min = min;
            this.max = max;
            this.step = step;
            this.onValueChanged = onValueChanged;
            this.updateMessage();
        }

        /** @return the value of the setting the slider currently shows */
        private double currentValue() {
            return this.min + this.value * (this.max - this.min);
        }

        @Override
        protected void updateMessage() {
            double shown = currentValue();
            String text = this.step >= 1.0D
                    ? String.format(Locale.ROOT, "%.0f", shown)
                    : String.format(Locale.ROOT, "%.2f", shown);
            this.setMessage(Options.genericValueLabel(this.label, Component.literal(text)));
        }

        @Override
        protected void applyValue() {
            // The consumer is still null while the super constructor runs, which does not change the value.
            if (this.onValueChanged == null) {
                return;
            }
            double snapped = Math.round(currentValue() / this.step) * this.step;
            if (this.step >= 1.0D) {
                this.onValueChanged.accept((double) Math.round(snapped));
            } else {
                // Snap away the floating point noise of the multiplication (0.14 * 100 / 100).
                this.onValueChanged.accept(Math.round(snapped * 100.0D) / 100.0D);
            }
        }
    }

    /**
     * The block that open water freezes into, shown as a small three dimensional block inside an
     * empty vanilla slot right next to the ice type setting. The block goes through the regular
     * GUI item path; its stack is built from a direct holder with an empty component map, because
     * the default components of the items are only bound after the first world load. Should that
     * ever fail, the flat texture of the block is drawn instead.
     *
     * <p>The widget is only as big as the slot and centres itself in the right half of its row,
     * so the hover area and the tooltip match the block that is actually visible.</p>
     */
    private static final class IcePreview extends AbstractWidget {
        private static final Identifier SLOT_SPRITE = Identifier.withDefaultNamespace("container/slot");

        private Block shownBlock;
        private ItemStack shownStack;
        private boolean itemUnavailable;

        private IcePreview() {
            super(0, 0, SLOT_SIZE, SLOT_SIZE, Component.empty());
            this.active = false;
        }

        /** Centres the small slot in the right half of the row that the list puts us into. */
        @Override
        public void setPosition(int x, int y) {
            this.setX(x + (OPTION_WIDTH - SLOT_SIZE) / 2);
            this.setY(y + (OPTION_HEIGHT - SLOT_SIZE) / 2);
        }

        @Override
        protected void extractWidgetRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY,
                float partialTick) {
            Block block = Config.iceType.block();
            if (block != this.shownBlock) {
                this.shownBlock = block;
                this.shownStack = null;
                this.itemUnavailable = false;
                this.setTooltip(Tooltip.create(block.getName()));
            }

            int x = this.getX();
            int y = this.getY();
            graphics.blitSprite(RenderPipelines.GUI_TEXTURED, SLOT_SPRITE, x, y, SLOT_SIZE, SLOT_SIZE);

            ItemStack stack = this.stackOf(block);
            if (stack != null) {
                try {
                    // One pixel into the slot, the same as an item in an inventory slot.
                    graphics.fakeItem(stack, x + 1, y + 1);
                } catch (RuntimeException exception) {
                    this.itemUnavailable = true;
                    this.shownStack = null;
                    SnowyWeather2.LOGGER.warn("The 3d ice preview failed, falling back to the texture", exception);
                }
            }
            if (stack == null || this.itemUnavailable) {
                this.drawTextureFallback(graphics, block, x, y);
            }
        }

        /** @return the stack that shows the given block, or null while the game cannot build one */
        private ItemStack stackOf(Block block) {
            if (this.itemUnavailable) {
                return null;
            }
            if (this.shownStack == null) {
                try {
                    Item item = block.asItem();
                    ItemStack stack = new ItemStack(Holder.direct(item, DataComponentMap.EMPTY));
                    stack.set(DataComponents.ITEM_MODEL, BuiltInRegistries.ITEM.getKey(item));
                    this.shownStack = stack;
                } catch (RuntimeException exception) {
                    this.itemUnavailable = true;
                    SnowyWeather2.LOGGER.warn("The 3d ice preview failed, falling back to the texture", exception);
                }
            }
            return this.shownStack;
        }

        /** Draws the flat particle texture of the block, the way the preview looked before. */
        private void drawTextureFallback(GuiGraphicsExtractor graphics, Block block, int x, int y) {
            TextureAtlasSprite sprite = Minecraft.getInstance().getModelManager()
                    .getBlockStateModelSet()
                    .getParticleMaterial(block.defaultBlockState())
                    .sprite();
            graphics.blitSprite(RenderPipelines.GUI_TEXTURED, sprite,
                    x + 1, y + 1, SLOT_SIZE - 2, SLOT_SIZE - 2);
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput output) {}
    }
}
