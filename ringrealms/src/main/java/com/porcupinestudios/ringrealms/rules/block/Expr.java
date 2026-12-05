package com.porcupinestudios.ringrealms.rules.block;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import net.minecraft.resources.ResourceLocation;

/**
 * A value block in a rule program (the round blocks of Scratch). Everything is a number; conditions are 1 (true) or
 * 0 (false), so a comparison can go anywhere a number can.
 */
public sealed interface Expr {
    String type();

    double eval(RuleContext ctx);

    /** Every block in this expression, itself included (for unlock checks). */
    default void collect(List<String> out) {
        out.add(type());
    }

    Codec<Expr> CODEC = Codec.recursive("ringrealms_expr", self -> Codec.STRING.partialDispatch("type",
            b -> com.mojang.serialization.DataResult.success(b.type()), t -> {
                // an unknown block is a decode error (bad JSON from a player), never an exception
                try {
                    return com.mojang.serialization.DataResult.success(codec(t, self));
                } catch (IllegalArgumentException e) {
                    return com.mojang.serialization.DataResult.error(e::getMessage);
                }
            }));

    private static MapCodec<? extends Expr> codec(String type, Codec<Expr> self) {
        return switch (type) {
            case "num" -> Num.CODEC;
            case "read" -> Read.CODEC;
            case "stock" -> Stock.CODEC;
            case "get" -> Get.CODEC;
            case "math" -> RecordCodecBuilder.<Math>mapCodec(i -> i.group(
                    Codec.STRING.fieldOf("op").forGetter(Math::op),
                    self.fieldOf("a").forGetter(Math::a),
                    self.fieldOf("b").forGetter(Math::b)).apply(i, Math::new));
            case "compare" -> RecordCodecBuilder.<Compare>mapCodec(i -> i.group(
                    Codec.STRING.fieldOf("op").forGetter(Compare::op),
                    self.fieldOf("a").forGetter(Compare::a),
                    self.fieldOf("b").forGetter(Compare::b)).apply(i, Compare::new));
            case "logic" -> RecordCodecBuilder.<Logic>mapCodec(i -> i.group(
                    Codec.STRING.fieldOf("op").forGetter(Logic::op),
                    self.fieldOf("a").forGetter(Logic::a),
                    self.fieldOf("b").forGetter(Logic::b)).apply(i, Logic::new));
            case "not" -> self.fieldOf("a").xmap(Not::new, Not::a);
            case "caravan" -> Caravan.CODEC;
            default -> throw new IllegalArgumentException("Unknown rule value block: " + type);
        };
    }

    static boolean truthy(double v) {
        return v != 0 && !Double.isNaN(v);
    }

    /** A number typed in. */
    record Num(double value) implements Expr {
        static final MapCodec<Num> CODEC = Codec.DOUBLE.fieldOf("value").xmap(Num::new, Num::value);

        public String type() {
            return "num";
        }

        public double eval(RuleContext ctx) {
            return value;
        }
    }

    /** A colony reading by name: {@code population}, {@code mood}, {@code food_days}, {@code hour}... */
    record Read(String name) implements Expr {
        static final MapCodec<Read> CODEC = Codec.STRING.fieldOf("name").xmap(Read::new, Read::name);

        public String type() {
            return "read";
        }

        public double eval(RuleContext ctx) {
            return ctx.read(name);
        }
    }

    /** How many of an item the colony's stores hold. */
    record Stock(ResourceLocation item) implements Expr {
        static final MapCodec<Stock> CODEC = ResourceLocation.CODEC.fieldOf("item").xmap(Stock::new, Stock::item);

        public String type() {
            return "stock";
        }

        public double eval(RuleContext ctx) {
            return ctx.stock(item);
        }
    }

    /**
     * A caravan prefab, called by its name: {@code reading} is one of {@link RuleBlocks#CARAVAN_READINGS} (home 1 or
     * 0, away, members, animals, cargo, days_out, last_profit, trips).
     */
    record Caravan(String name, String reading) implements Expr {
        static final MapCodec<Caravan> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                Codec.STRING.fieldOf("name").forGetter(Caravan::name),
                Codec.STRING.optionalFieldOf("reading", "home").forGetter(Caravan::reading))
                .apply(i, Caravan::new));

        public String type() {
            return "caravan";
        }

        public double eval(RuleContext ctx) {
            return ctx.caravan(name, reading);
        }
    }

    /** A variable the player's rules set. */
    record Get(String name) implements Expr {
        static final MapCodec<Get> CODEC = Codec.STRING.fieldOf("name").xmap(Get::new, Get::name);

        public String type() {
            return "get";
        }

        public double eval(RuleContext ctx) {
            return ctx.get(name);
        }
    }

    /** + - * / min max. Dividing by 0 gives 0. */
    record Math(String op, Expr a, Expr b) implements Expr {
        public String type() {
            return "math";
        }

        public double eval(RuleContext ctx) {
            double x = a.eval(ctx);
            double y = b.eval(ctx);
            return switch (op) {
                case "+" -> x + y;
                case "-" -> x - y;
                case "*" -> x * y;
                case "/" -> y == 0 ? 0 : x / y;
                case "min" -> java.lang.Math.min(x, y);
                case "max" -> java.lang.Math.max(x, y);
                default -> 0;
            };
        }

        public void collect(List<String> out) {
            out.add(type());
            a.collect(out);
            b.collect(out);
        }
    }

    /** {@code < <= > >= = !=}: 1 or 0. */
    record Compare(String op, Expr a, Expr b) implements Expr {
        public String type() {
            return "compare";
        }

        public double eval(RuleContext ctx) {
            double x = a.eval(ctx);
            double y = b.eval(ctx);
            boolean r = switch (op) {
                case "<" -> x < y;
                case "<=" -> x <= y;
                case ">" -> x > y;
                case ">=" -> x >= y;
                case "=", "==" -> x == y;
                case "!=" -> x != y;
                default -> false;
            };
            return r ? 1 : 0;
        }

        public void collect(List<String> out) {
            out.add(type());
            a.collect(out);
            b.collect(out);
        }
    }

    /** {@code and}, {@code or}: 1 or 0. */
    record Logic(String op, Expr a, Expr b) implements Expr {
        public String type() {
            return "logic";
        }

        public double eval(RuleContext ctx) {
            boolean x = truthy(a.eval(ctx));
            boolean r = op.equals("or") ? x || truthy(b.eval(ctx)) : x && truthy(b.eval(ctx));
            return r ? 1 : 0;
        }

        public void collect(List<String> out) {
            out.add(type());
            a.collect(out);
            b.collect(out);
        }
    }

    record Not(Expr a) implements Expr {
        public String type() {
            return "not";
        }

        public double eval(RuleContext ctx) {
            return truthy(a.eval(ctx)) ? 0 : 1;
        }

        public void collect(List<String> out) {
            out.add(type());
            a.collect(out);
        }
    }
}
