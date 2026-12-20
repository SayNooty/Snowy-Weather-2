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
import net.minecraft.client.Options;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.ContainerObjectSelectionList;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarratableEntry;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.OptionsSubScreen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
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
 *
 * <p>This Minecraft version builds its option lists out of {@code OptionInstance} settings, so
 * this screen brings its own scrollable list ({@link ConfigOptionsList}) that holds plain
 * widgets instead.</p>
 */
public final class ConfigScreen extends OptionsSubScreen {
    /** Translation prefix of the title, the labels, the values and the tooltips of this screen. */
    private static final String LANG_PREFIX = "snowy_weather_2.configuration.";

    /** The size of one option button, the same as in the vanilla option screens. */
    private static final int OPTION_WIDTH = 150;
    private static final int OPTION_HEIGHT = 20;
    /** The width of a row of the option list, for settings whose name does not fit in half. */
    private static final int ROW_WIDTH = 310;
    /** The height of one row of the option list, the same as the vanilla option lists. */
    private static final int ROW_HEIGHT = 25;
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
     * subsections of the gameplay section can sit closer to the section above them than
     * plain list rows do.
     */
    @Override
    protected void init() {
        this.configList = new ConfigOptionsList(this.minecraft, this.width, this.height);
        this.addWidget(this.configList);
        this.addOptions();
        this.addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, button -> this.onClose())
                .bounds(this.width / 2 - 100, this.height - 26, 200, 20)
                .build());
    }

    /**
     * Adds the two sections of settings, two settings per row like the vanilla options. The
     * gameplay section starts with the two settings with the long names, then the subsections
     * "Snow" and "Ice".
     */
    private void addOptions() {
        this.configList.addSectionHeader(sectionOf("weather"), 9);
        this.configList.addRow(
                intSlider("snowLayers", 0, 8, () -> Config.snowLayers, value -> Config.snowLayers = value),
                toggle("snowBlocks", () -> Config.snowBlocks, value -> Config.snowBlocks = value));
        this.configList.addRow(
                cycle("accumulationSpeed", Config.accumulationSpeed,
                        value -> Config.accumulationSpeed = value, Config.AccumulationSpeed.values()),
                decimalSlider("temperatureAdjustment", -2.0D, 0.14D,
                        () -> Config.temperatureAdjustment, value -> Config.temperatureAdjustment = value));
        this.configList.addRow(
                toggle("thundersnow", () -> Config.thundersnow, value -> Config.thundersnow = value));

        this.configList.addSectionHeader(sectionOf("gameplay"), 9);
        // The two settings with the long names get a row of their own, as their names with
        // the value do not fit into a half wide button.
        this.configList.addRow(wideToggle("snowyVegetation", () -> Config.snowyVegetation,
                value -> Config.snowyVegetation = value));
        this.configList.addRow(wideToggle("snowyMobVariants", () -> Config.snowyMobVariants,
                value -> Config.snowyMobVariants = value));

        this.configList.addSectionHeader(subsectionOf("snow"), 4);
        this.configList.addRow(
                toggle("snowSlowdown", () -> Config.snowSlowdown, value -> Config.snowSlowdown = value),
                decimalSlider("snowSlowdownStrength", 0.0D, 1.0D,
                        () -> Config.snowSlowdownStrength, value -> Config.snowSlowdownStrength = value));
        this.configList.addRow(
                intSlider("snowSlowdownMinLayers", 1, 8, () -> Config.snowSlowdownMinLayers,
                        value -> Config.snowSlowdownMinLayers = value));

        this.configList.addSectionHeader(subsectionOf("ice"), 4);
        this.configList.addRow(
                toggle("freezeWater", () -> Config.freezeWater, value -> Config.freezeWater = value),
                cycle("freezeSpeed", Config.freezeSpeed, value -> Config.freezeSpeed = value,
                        Config.FreezeSpeed.values()));
        this.configList.addRow(
                cycle("iceType", Config.iceType, value -> Config.iceType = value, Config.IceType.values()),
                new IcePreview());
    }

    /** Draws the screen: background, the scrollable list, the title and the buttons. */
    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        this.renderBackground(graphics);
        this.configList.render(graphics, mouseX, mouseY, partialTick);
        graphics.drawCenteredString(this.font, this.title, this.width / 2, 20, 0xFFFFFF);
        super.render(graphics, mouseX, mouseY, partialTick);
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
    private AbstractWidget wideToggle(String key, BooleanSupplier value, Consumer<Boolean> setter) {
        return toggle(key, value, setter, ROW_WIDTH);
    }

    /** A setting that cycles through the constants of an enum. */
    private <T extends Enum<T>> AbstractWidget cycle(String key, T current, Consumer<T> setter, T[] constants) {
        return CycleButton.<T>builder(ConfigScreen::nameOf)
                .withValues(constants)
                .withInitialValue(current)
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
     * The scrollable list of the settings. The vanilla option list of this Minecraft version
     * only accepts {@code OptionInstance} settings, so this screen uses the plain container
     * list underneath it and arranges widgets, section titles and subsection titles itself.
     */
    private static final class ConfigOptionsList
            extends ContainerObjectSelectionList<Row> {

        private ConfigOptionsList(Minecraft minecraft, int width, int height) {
            super(minecraft, width, height, 32, height - 32, ROW_HEIGHT);
        }

        @Override
        public int getRowWidth() {
            return ROW_WIDTH;
        }

        /**
         * Draws the scrollbar just past the right edge of the row instead of at the vanilla
         * offset, which would land on top of the right column of buttons of this wider row.
         */
        @Override
        protected int getScrollbarPosition() {
            return this.getRowRight() + 1;
        }

        /** Adds the title of a section or subsection as a row of the list. */
        private void addSectionHeader(Component text, int paddingTop) {
            this.addEntry(new TitleRow(text, paddingTop));
        }

        /** Adds a row of up to two setting buttons. */
        private void addRow(AbstractWidget... widgets) {
            this.addEntry(new WidgetRow(List.of(widgets)));
        }
    }

    /** One row of the settings list: a title line or a group of setting buttons. */
    private abstract static class Row extends ContainerObjectSelectionList.Entry<Row> {
    }

    /**
     * The title of a section or subsection: the same small left aligned line as a vanilla
     * section title, drawn inside a plain row of the option list. The padding pulls the
     * subsection titles closer to the section above them.
     */
    private static final class TitleRow extends Row {
        private final Component text;
        private final int paddingTop;

        private TitleRow(Component text, int paddingTop) {
            this.text = text;
            this.paddingTop = paddingTop;
        }

        @Override
        public void render(GuiGraphics graphics, int index, int top, int left, int width, int height,
                int mouseX, int mouseY, boolean hovering, float delta) {
            graphics.drawString(Minecraft.getInstance().font, this.text, left,
                    top + this.paddingTop, 0xFFFFFF);
        }

        @Override
        public List<? extends GuiEventListener> children() {
            return List.of();
        }

        @Override
        public List<? extends NarratableEntry> narratables() {
            return List.of();
        }
    }

    /**
     * A row of one or two setting buttons: the first button sits in the left half of the row,
     * the second in the right half, exactly like the vanilla option screens. A button that
     * spans the whole row (the settings with the long names) starts at the left edge, and a
     * widget that is smaller than a button (the ice preview) is centred in its half.
     */
    private static final class WidgetRow extends Row {
        private final List<AbstractWidget> widgets;

        private WidgetRow(List<AbstractWidget> widgets) {
            this.widgets = widgets;
        }

        @Override
        public void render(GuiGraphics graphics, int index, int top, int left, int width, int height,
                int mouseX, int mouseY, boolean hovering, float delta) {
            for (int i = 0; i < this.widgets.size(); i++) {
                AbstractWidget widget = this.widgets.get(i);
                int widgetWidth = widget.getWidth();
                int x = widgetWidth >= ROW_WIDTH
                        ? left
                        : left + i * (OPTION_WIDTH + 10) + (OPTION_WIDTH - widgetWidth) / 2;
                widget.setX(x);
                widget.setY(top + (ROW_HEIGHT - widget.getHeight()) / 2);
                widget.render(graphics, mouseX, mouseY, delta);
            }
        }

        @Override
        public List<? extends GuiEventListener> children() {
            return this.widgets;
        }

        @Override
        public List<? extends NarratableEntry> narratables() {
            return this.widgets;
        }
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
     * GUI item path. This Minecraft version has no GUI sprite drawing yet, so the slot frame is
     * filled in the vanilla slot colours instead.
     *
     * <p>The widget is only as big as the slot, so the hover area and the tooltip match the
     * block that is actually visible.</p>
     */
    private static final class IcePreview extends AbstractWidget {
        private Block shownBlock;
        private ItemStack shownStack;

        private IcePreview() {
            super(0, 0, SLOT_SIZE, SLOT_SIZE, Component.empty());
            this.active = false;
        }

        @Override
        protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            Block block = Config.iceType.block();
            if (block != this.shownBlock) {
                this.shownBlock = block;
                this.shownStack = null;
                this.setTooltip(Tooltip.create(Component.translatable(block.asItem().getDescriptionId())));
            }

            int x = this.getX();
            int y = this.getY();
            // The empty slot: dark border, grey inside - the colours of the vanilla slot.
            graphics.fill(x, y, x + SLOT_SIZE, y + SLOT_SIZE, 0xFF373737);
            graphics.fill(x + 1, y + 1, x + SLOT_SIZE - 1, y + SLOT_SIZE - 1, 0xFF8B8B8B);

            ItemStack stack = this.stackOf(block);
            if (stack != null) {
                // One pixel into the slot, the same as an item in an inventory slot.
                graphics.renderItem(stack, x + 1, y + 1);
            }
        }

        /** @return the stack that shows the given block, or null while the game cannot build one */
        private ItemStack stackOf(Block block) {
            if (this.shownStack == null) {
                try {
                    this.shownStack = new ItemStack(block.asItem());
                } catch (RuntimeException exception) {
                    SnowyWeather2.LOGGER.warn("The 3d ice preview failed", exception);
                }
            }
            return this.shownStack;
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput output) {}
    }
}
