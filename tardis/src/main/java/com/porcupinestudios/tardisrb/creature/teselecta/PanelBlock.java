package com.porcupinestudios.tardisrb.creature.teselecta;

import java.util.List;
import java.util.Optional;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * A panel of buttons for one part of the machine: legs, neck, hands or systems. The button pressed is the one looked
 * at; which buttons a panel has, in rows from the far side to the near, is {@code controls.panels} in tuning.json.
 */
public class PanelBlock extends StationBlock {
    /** The part of the top the buttons cover, in sixteenths, on a panel facing south. */
    static final double LEFT = 1;
    static final double RIGHT = 15;
    static final double FAR = 2;
    static final double NEAR = 15;

    private final String panel;

    public PanelBlock(Properties properties, String panel) {
        super(properties, Block.box(0, 0, 0, 16, 12, 16), (p, v, held) -> { });
        this.panel = panel;
    }

    public String panel() {
        return panel;
    }

    /** The button at {@code hit}, or null. Both sides. */
    @Nullable
    private Controls.Act button(BlockState state, BlockPos pos, BlockHitResult hit) {
        List<List<String>> rows = TeselectaTuning.get().controls().panels().getOrDefault(panel, List.of());
        Vec3 in = hit.getLocation().subtract(Vec3.atLowerCornerOf(pos)).subtract(0.5, 0, 0.5);
        Direction front = state.getValue(FACING);
        Direction right = front.getCounterClockWise(); // as seen by someone in front of it
        double x = (in.x * right.getStepX() + in.z * right.getStepZ() + 0.5) * 16;
        double z = (in.x * front.getStepX() + in.z * front.getStepZ() + 0.5) * 16;
        if (hit.getDirection() != Direction.UP || rows.isEmpty() || x < LEFT || x >= RIGHT || z < FAR || z >= NEAR) {
            return null;
        }
        List<String> row = rows.get((int) ((z - FAR) / (NEAR - FAR) * rows.size()));
        return row.isEmpty() ? null : Controls.Act.of(row.get((int) ((x - LEFT) / (RIGHT - LEFT) * row.size())));
    }

    /** What to call the button at {@code hit}; for the screen. */
    public Optional<Component> label(BlockState state, BlockPos pos, BlockHitResult hit) {
        return Optional.ofNullable(button(state, pos, hit)).map(a -> Component.translatable(a.key()));
    }

    @Override
    protected void use(Level level, BlockPos pos, BlockState state, Player player, ItemStack held,
            BlockHitResult hit) {
        Controls.Act act = button(state, pos, hit);
        if (act == null || !(player instanceof ServerPlayer p)) {
            return;
        }
        Fleet.Vessel v = Fleet.at(level, pos).orElse(null);
        if (v == null) {
            p.displayClientMessage(Component.translatable("teselecta.station_dead"), true);
        } else if (!refuse(p, v) && !notCrew(p, v)) {
            level.playSound(null, pos, TeselectaSounds.STATION.get(), SoundSource.BLOCKS, 0.5F,
                    0.8F + 0.06F * (act.ordinal() % 8));
            v.machine(p.server).ifPresentOrElse(m -> m.controls().press(p, act, held),
                    () -> p.displayClientMessage(Component.translatable("teselecta.helm_dead"), true));
        }
    }
}
