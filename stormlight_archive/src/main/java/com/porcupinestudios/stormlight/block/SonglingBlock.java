package com.porcupinestudios.stormlight.block;

import com.porcupinestudios.stormlight.entity.CreatureStats;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.GlowLichenBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Songlings (canon, TWoK Interlude 2: fist-sized shelled creatures, a peaked disc with four arms that reach out from
 * the sides and scrape rhythms along its top, held to a rock wall by four squat legs). Ours cling to rock faces like
 * lichen and play a rhythm of their own (from where they sit) every few ticks while someone is within
 * {@code hear_radius}, and fall quiet when anyone comes within {@code quiet_radius} (our guess). Numbers:
 * creature/songling.json.
 */
public class SonglingBlock extends GlowLichenBlock {
    private static final CreatureStats STATS = CreatureStats.load("songling");

    public SonglingBlock(Properties properties) {
        super(properties);
    }

    @Override
    public boolean isValidBonemealTarget(LevelReader level, BlockPos pos, BlockState state) {
        return false;           // a creature, not a lichen
    }

    @Override
    protected boolean isRandomlyTicking(BlockState state) {
        return true;
    }

    /** Worldgen songlings have no tick yet: a random tick starts their song. */
    @Override
    protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (!level.getBlockTicks().hasScheduledTick(pos, this)) {
            level.scheduleTick(pos, this, beatTicks());
        }
    }

    @Override
    protected void onPlace(BlockState state, net.minecraft.world.level.Level level, BlockPos pos, BlockState old, boolean moving) {
        super.onPlace(state, level, pos, old, moving);
        if (!level.isClientSide && !old.is(this)) {
            level.scheduleTick(pos, this, beatTicks());
        }
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        double x = pos.getX() + 0.5, y = pos.getY() + 0.5, z = pos.getZ() + 0.5;
        Player near = level.getNearestPlayer(x, y, z, STATS.get("hear_radius"), false);
        if (near == null) {
            level.scheduleTick(pos, this, (int) STATS.get("idle_ticks"));
            return;
        }
        if (singing(level, pos, near)) {
            float pitch = (float) (STATS.get("pitch_low") + (STATS.get("pitch_high") - STATS.get("pitch_low")) * pitchOf(pos, beat(level)));
            level.playSound(null, pos, SoundEvents.BASALT_HIT, SoundSource.AMBIENT, (float) STATS.get("volume"), pitch);
        }
        level.scheduleTick(pos, this, beatTicks());
    }

    /** Whether it sounds on this beat: its own rhythm (8 beats from where it sits) and nobody close. */
    public static boolean singing(ServerLevel level, BlockPos pos, Player near) {
        if (near.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) <= Mth.square(STATS.get("quiet_radius"))) {
            return false;
        }
        return (rhythm(pos) >> beat(level) & 1) == 1;
    }

    /** Eight beats, at least three of them struck, from the position. */
    public static int rhythm(BlockPos pos) {
        int r = (int) (Mth.getSeed(pos) >>> 7) & 0xFF;
        return Integer.bitCount(r) >= 3 ? r : r | 0b10010010;
    }

    private static int beat(ServerLevel level) {
        return (int) (level.getGameTime() / beatTicks() % 8);
    }

    private static float pitchOf(BlockPos pos, int beat) {
        return ((Mth.getSeed(pos) >>> (13 + beat * 2)) & 3) / 3f;
    }

    private static int beatTicks() {
        return (int) STATS.get("beat_ticks");
    }
}
