package com.minecraftcam.client;

import com.minecraftcam.config.CamConfig;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;

import java.util.function.BooleanSupplier;
import java.util.function.DoubleConsumer;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** Comandi client: /minecraftcam <opzione> [valore] - tutte le modifiche sono live e salvate in config.json. */
public final class CamCommands {

    public static void register(CommandDispatcher<CommandSourceStack> d) {
        CamConfig c = CamConfig.get();
        LiteralArgumentBuilder<CommandSourceStack> root = Commands.literal("minecraftcam");

        root.then(num("distance", 0.3, 20, v -> c.distance = (float) v, () -> c.distance));
        root.then(num("height", -5, 5, v -> c.heightOffset = (float) v, () -> c.heightOffset));
        root.then(num("side", -10, 10, v -> c.sideOffset = (float) v, () -> c.sideOffset));
        root.then(num("fov", 10, 110, v -> c.fov = (float) v, () -> c.fov));
        root.then(num("smoothing", 0, 50, v -> c.smoothing = (float) v, () -> c.smoothing));
        root.then(num("pipwidth", 64, 3840, v -> c.pipWidth = (int) v, () -> c.pipWidth));
        root.then(num("pipcorner", 0, 3, v -> c.pipCorner = (int) v, () -> c.pipCorner)); // 0 TL, 1 TR, 2 BL, 3 BR
        root.then(num("pipmargin", 0, 200, v -> c.pipMargin = (int) v, () -> c.pipMargin));
        root.then(num("resolution", 144, 2160, v -> c.captureHeight = (int) v, () -> c.captureHeight));
        root.then(num("fps", 0, 240, v -> c.maxFps = (int) v, () -> c.maxFps));
        root.then(bool("pip", b -> c.showPip = b, () -> c.showPip));
        root.then(bool("indicator", b -> c.showIndicator = b, () -> c.showIndicator));
        root.then(bool("lowres", b -> c.lowResPass = b, () -> c.lowResPass));
        root.then(bool("messages", b -> c.showMessages = b, () -> c.showMessages));
        root.then(bool("window", b -> c.separateWindow = b, () -> c.separateWindow));

        root.then(Commands.literal("reload").executes(ctx -> {
            CamConfig.load();
            ExpressionManager.reload();
            return msg(ctx, "Config e texture espressioni ricaricate (" + ExpressionManager.dir() + ")");
        }));
        root.then(Commands.literal("status").executes(ctx -> msg(ctx,
                "distance=" + c.distance + " height=" + c.heightOffset + " side=" + c.sideOffset + " fov=" + c.fov
                + " smoothing=" + c.smoothing + " pipwidth=" + c.pipWidth + " pipcorner=" + c.pipCorner
                + " resolution=" + c.captureHeight + " fps=" + c.maxFps + " window=" + c.separateWindow)));

        d.register(root);
    }

    private static LiteralArgumentBuilder<CommandSourceStack> num(String name, double min, double max,
                                                                  DoubleConsumer set, Supplier<Number> get) {
        return Commands.literal(name)
                .executes(ctx -> msg(ctx, name + " = " + get.get()))
                .then(Commands.argument("value", DoubleArgumentType.doubleArg(min, max)).executes(ctx -> {
                    set.accept(DoubleArgumentType.getDouble(ctx, "value"));
                    CamConfig.get().clamp();
                    CamConfig.save();
                    return msg(ctx, name + " = " + get.get());
                }));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> bool(String name, Consumer<Boolean> set, BooleanSupplier get) {
        return Commands.literal(name)
                .executes(ctx -> msg(ctx, name + " = " + get.getAsBoolean()))
                .then(Commands.argument("value", BoolArgumentType.bool()).executes(ctx -> {
                    set.accept(BoolArgumentType.getBool(ctx, "value"));
                    CamConfig.save();
                    return msg(ctx, name + " = " + get.getAsBoolean());
                }));
    }

    private static int msg(CommandContext<CommandSourceStack> ctx, String s) {
        ctx.getSource().sendSuccess(() -> Component.literal("[MinecraftCam] " + s), false);
        return 1;
    }

    private CamCommands() {}
}
