package io.github.svgbml.minepather.mixin;

import com.mojang.brigadier.ParseResults;
import com.mojang.brigadier.context.StringRange;
import com.mojang.brigadier.suggestion.Suggestion;
import com.mojang.brigadier.suggestion.Suggestions;
import io.github.svgbml.minepather.MinePatherClient;
//? if >=1.19 {
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
//?} else {
/*import net.fabricmc.fabric.api.client.command.v1.FabricClientCommandSource;
*///?}
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.CommandSuggestions;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.util.FormattedCharSequence;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;

/**
 * Chat suggestions for "#path ..." like vanilla gives for "/...": the text is completed as "pk path ..." against
 * the client command tree, and the suggestion ranges are moved back onto the "#" text.
 */
@Mixin(CommandSuggestions.class)
public abstract class CommandSuggestionsMixin {
    @Shadow @Final Minecraft minecraft;
    @Shadow @Final EditBox input;
    @Shadow @Final private List<FormattedCharSequence> commandUsage;
    @Shadow private ParseResults<SharedSuggestionProvider> currentParse;
    @Shadow private CompletableFuture<Suggestions> pendingSuggestions;
    @Shadow private CommandSuggestions.SuggestionsList suggestions;
    @Shadow boolean keepSuggestions;

    @Shadow
    public abstract void showSuggestions(boolean narrateFirstSuggestion);

    @Inject(method = "updateCommandInfo", at = @At("HEAD"), cancellable = true)
    private void minepather$suggestHashCommands(CallbackInfo ci) {
        String text = input.getValue();
        String prefix = MinePatherClient.PREFIX;
        if (!text.startsWith(prefix) || minecraft.getConnection() == null) return;
        ci.cancel();
        currentParse = null;
        if (!keepSuggestions) {
            input.setSuggestion(null);
            suggestions = null;
        }
        commandUsage.clear();
        int cursor = input.getCursorPosition();
        if (cursor < prefix.length()) {
            pendingSuggestions = null;
            return;
        }
        String command = "pk " + text.substring(prefix.length());
        int shift = "pk ".length() - prefix.length();
        var source = (FabricClientCommandSource) minecraft.getConnection().getSuggestionsProvider();
        var dispatcher = MinePatherClient.dispatcher();
        var parse = dispatcher.parse(command.substring(0, cursor + shift), source);
        CompletableFuture<Suggestions> future = dispatcher.getCompletionSuggestions(parse, cursor + shift)
                .thenApply(s -> shifted(s, -shift));
        pendingSuggestions = future;
        future.thenRun(() -> minecraft.execute(() -> {
            //? if >=1.19 {
            if (pendingSuggestions == future && minecraft.options.autoSuggestions().get()) showSuggestions(false);
            //?} else {
            /*if (pendingSuggestions == future && minecraft.options.autoSuggestions) showSuggestions(false);
            *///?}
        }));
    }

    private static Suggestions shifted(Suggestions s, int by) {
        List<Suggestion> list = new ArrayList<>();
        for (Suggestion x : s.getList()) list.add(new Suggestion(moved(x.getRange(), by), x.getText(), x.getTooltip()));
        return new Suggestions(moved(s.getRange(), by), list);
    }

    private static StringRange moved(StringRange r, int by) {
        return new StringRange(Math.max(0, r.getStart() + by), Math.max(0, r.getEnd() + by));
    }
}
