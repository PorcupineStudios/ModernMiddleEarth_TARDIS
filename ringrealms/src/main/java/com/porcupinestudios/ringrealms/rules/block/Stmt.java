package com.porcupinestudios.ringrealms.rules.block;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import net.minecraft.resources.ResourceLocation;

/** A command block in a rule program (the stacking blocks of Scratch). */
public sealed interface Stmt {
    String type();

    void run(RuleContext ctx, int depth);

    default void collect(List<String> out) {
        out.add(type());
    }

    Codec<Stmt> CODEC = Codec.recursive("ringrealms_stmt", self -> Codec.STRING.partialDispatch("type",
            b -> com.mojang.serialization.DataResult.success(b.type()), t -> {
                // an unknown block is a decode error (bad JSON from a player), never an exception
                try {
                    return com.mojang.serialization.DataResult.success(codec(t, self));
                } catch (IllegalArgumentException e) {
                    return com.mojang.serialization.DataResult.error(e::getMessage);
                }
            }));

    private static MapCodec<? extends Stmt> codec(String type, Codec<Stmt> self) {
        return switch (type) {
            case "if" -> RecordCodecBuilder.<If>mapCodec(i -> i.group(
                    Expr.CODEC.fieldOf("cond").forGetter(If::cond),
                    self.listOf().optionalFieldOf("then", List.of()).forGetter(If::then),
                    self.listOf().optionalFieldOf("else", List.of()).forGetter(If::otherwise))
                    .apply(i, If::new));
            case "set_var" -> RecordCodecBuilder.<SetVar>mapCodec(i -> i.group(
                    Codec.STRING.fieldOf("name").forGetter(SetVar::name),
                    Expr.CODEC.fieldOf("value").forGetter(SetVar::value)).apply(i, SetVar::new));
            case "set_quota" -> RecordCodecBuilder.<SetQuota>mapCodec(i -> i.group(
                    ResourceLocation.CODEC.fieldOf("job").forGetter(SetQuota::job),
                    Expr.CODEC.fieldOf("value").forGetter(SetQuota::value)).apply(i, SetQuota::new));
            case "set_target" -> RecordCodecBuilder.<SetTarget>mapCodec(i -> i.group(
                    ResourceLocation.CODEC.fieldOf("item").forGetter(SetTarget::item),
                    Expr.CODEC.fieldOf("value").forGetter(SetTarget::value)).apply(i, SetTarget::new));
            case "send_caravan" -> SendCaravan.CODEC;
            default -> throw new IllegalArgumentException("Unknown rule block: " + type);
        };
    }

    /** Deepest nesting a program may use (a program from a file can't blow the stack). */
    int MAX_DEPTH = 32;

    /** if / then / else. */
    record If(Expr cond, List<Stmt> then, List<Stmt> otherwise) implements Stmt {
        public String type() {
            return "if";
        }

        public void run(RuleContext ctx, int depth) {
            if (depth > MAX_DEPTH) {
                return;
            }
            for (Stmt s : Expr.truthy(cond.eval(ctx)) ? then : otherwise) {
                s.run(ctx, depth + 1);
            }
        }

        public void collect(List<String> out) {
            out.add(type());
            cond.collect(out);
            then.forEach(s -> s.collect(out));
            otherwise.forEach(s -> s.collect(out));
        }
    }

    /** Sets a player variable (kept between runs). */
    record SetVar(String name, Expr value) implements Stmt {
        public String type() {
            return "set_var";
        }

        public void run(RuleContext ctx, int depth) {
            ctx.setVar(name, value.eval(ctx));
        }

        public void collect(List<String> out) {
            out.add(type());
            value.collect(out);
        }
    }

    /** Workloads: how many colonists should work a job (below 0 = as many as the places allow). */
    record SetQuota(ResourceLocation job, Expr value) implements Stmt {
        public String type() {
            return "set_quota";
        }

        public void run(RuleContext ctx, int depth) {
            ctx.setQuota(job, (int) java.lang.Math.round(value.eval(ctx)));
        }

        public void collect(List<String> out) {
            out.add(type());
            value.collect(out);
        }
    }

    /**
     * Sends a caravan prefab by name to the colony named {@code to}, selling everything over each {@code sell} order's
     * count and buying each {@code buy} order's count. Nothing happens if it is already out.
     */
    record SendCaravan(String name, String to, List<com.porcupinestudios.ringrealms.state.Caravan.Order> sell,
            List<com.porcupinestudios.ringrealms.state.Caravan.Order> buy) implements Stmt {
        static final MapCodec<SendCaravan> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                Codec.STRING.fieldOf("name").forGetter(SendCaravan::name),
                Codec.STRING.fieldOf("to").forGetter(SendCaravan::to),
                com.porcupinestudios.ringrealms.state.Caravan.Order.CODEC.listOf().optionalFieldOf("sell", List.of())
                        .forGetter(SendCaravan::sell),
                com.porcupinestudios.ringrealms.state.Caravan.Order.CODEC.listOf().optionalFieldOf("buy", List.of())
                        .forGetter(SendCaravan::buy))
                .apply(i, SendCaravan::new));

        public String type() {
            return "send_caravan";
        }

        public void run(RuleContext ctx, int depth) {
            if (ctx.caravan(name, "home") != 0) {
                ctx.sendCaravan(name, to, sell, buy);
            }
        }
    }

    /** Production targets: makers stop once the stores hold this many (below 0 = no target). */
    record SetTarget(ResourceLocation item, Expr value) implements Stmt {
        public String type() {
            return "set_target";
        }

        public void run(RuleContext ctx, int depth) {
            ctx.setTarget(item, (int) java.lang.Math.round(value.eval(ctx)));
        }

        public void collect(List<String> out) {
            out.add(type());
            value.collect(out);
        }
    }
}
