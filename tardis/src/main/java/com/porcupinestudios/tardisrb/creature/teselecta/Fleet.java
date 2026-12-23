package com.porcupinestudios.tardisrb.creature.teselecta;

import com.porcupinestudios.ringbearer.api.disguise.Disguises;
import com.porcupinestudios.ringbearer.api.people.Hold;
import com.porcupinestudios.ringbearer.api.people.People;
import com.porcupinestudios.ringbearer.api.people.Person;
import com.porcupinestudios.tardisrb.TardisRB;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.portal.DimensionTransition;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.server.ServerLifecycleHooks;
import qouteall.imm_ptl.core.api.PortalAPI;

/**
 * Every Teselecta's inside: one plot each in one shared dimension, built when somebody first goes in. Knows where each
 * machine is, who may use it, and moves people in, out and to the controls.
 */
public final class Fleet extends SavedData {
    public static final ResourceKey<Level> DIMENSION =
            ResourceKey.create(Registries.DIMENSION, TardisRB.id("teselecta"));
    private static final String NAME = "tardis_rb_teselecta";
    private static final int VERSION = 1;
    /** On a pilot who took the helm inside: the vessel to go back into. */
    private static final String HELM = "tardis_rb_teselecta_helm";
    private static final ResourceLocation SHRINK = TardisRB.id("miniaturised");
    private static final TicketType<ChunkPos> TICKET =
            TicketType.create("tardis_rb_teselecta", Comparator.comparingLong(ChunkPos::toLong), 100);

    /**
     * Someone in the crew.
     *
     * @param was the creature they were before the player hired them, whole; null for an officer or a person
     * @param person the colonist they are ({@link People}), whose life waits for them; null for anyone else
     */
    record Member(UUID officer, @Nullable CompoundTag was, @Nullable UUID person) {
        static Member officer(UUID id) {
            return new Member(id, null, null);
        }

        boolean hired() {
            return was != null || person != null;
        }
    }

    /** One machine's record. */
    public static final class Vessel {
        private final UUID id;
        private int plot = -1;
        private ResourceKey<Level> dimension = Level.OVERWORLD;
        private Vec3 at = Vec3.ZERO;
        @Nullable
        private UUID machine;
        @Nullable
        private UUID captain;
        private final Set<UUID> allowed = new HashSet<>();
        private boolean antibodies = true;
        private int nextAntibody;
        /** Post id to who holds it. Their work counts whether or not the inside is loaded. */
        private final Map<String, Member> crew = new LinkedHashMap<>();
        /** People taken aboard and not hired: the body standing for them to the person. */
        private final Map<UUID, UUID> captives = new LinkedHashMap<>();
        /** What the hired are good at. It can't change while they are here, so it is asked for once. */
        private final Map<UUID, Map<String, Double>> skills = new HashMap<>();

        private Vessel(UUID id) {
            this.id = id;
        }

        public UUID id() {
            return id;
        }

        public int plot() {
            return plot;
        }

        @Nullable
        public UUID captain() {
            return captain;
        }

        public boolean antibodies() {
            return antibodies;
        }

        public void setAntibodies(boolean on) {
            antibodies = on;
        }

        void setCaptain(UUID player) {
            captain = player;
            allowed.add(player);
        }

        void allow(UUID player) {
            allowed.add(player);
        }

        public boolean allows(UUID player) {
            return allowed.contains(player);
        }

        void track(Teselecta t) {
            machine = t.getUUID();
            dimension = t.level().dimension();
            at = t.position();
        }

        Map<String, Member> crew() {
            return crew;
        }

        /** The post {@code officer} holds, or null. */
        @Nullable
        String postOf(UUID officer) {
            for (Map.Entry<String, Member> e : crew.entrySet()) {
                if (e.getValue().officer.equals(officer)) {
                    return e.getKey();
                }
            }
            return null;
        }

        Map<UUID, UUID> captives() {
            return captives;
        }

        /** How well {@code post} is done: 1, and more for someone who brings the skill it asks for. */
        double knack(TeselectaTuning.Post post) {
            Member m = crew.get(post.id());
            MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
            if (m == null || m.person == null || post.skill().isEmpty() || server == null) {
                return 1;
            }
            return 1 + TeselectaTuning.get().crew().skillBonus() * skills.computeIfAbsent(m.person,
                    id -> People.of(server, id).map(Person::skills).orElse(Map.of()))
                    .getOrDefault(post.skill(), 0.0);
        }

        /** What the whole crew adds up to in {@code what} (the names in {@link TeselectaTuning.Post}). */
        public double gives(String what) {
            double sum = 0;
            for (TeselectaTuning.Post p : TeselectaTuning.get().crew().posts()) {
                if (crew.containsKey(p.id())) {
                    sum += p.gives().getOrDefault(what, 0.0) * knack(p);
                }
            }
            return sum;
        }

        /** The machine itself, when it is loaded. */
        public Optional<Teselecta> machine(MinecraftServer server) {
            ServerLevel level = server.getLevel(dimension);
            return level != null && machine != null && level.getEntity(machine) instanceof Teselecta t
                    ? Optional.of(t) : Optional.empty();
        }

        /** The corner its interior is built from. */
        public BlockPos corner() {
            TeselectaTuning.Inside t = TeselectaTuning.get().inside();
            return new BlockPos(plot * t.spacing(), t.floorY(), 0);
        }
    }

    private record Shrinking(Teselecta by, LivingEntity target, int[] ticks) {}

    private record Pending(ServerPlayer player, UUID vessel, int[] tries) {}

    /** Things under way; none outlives the server run. */
    private static final List<Shrinking> SHRINKING = new ArrayList<>();
    private static final List<Pending> MOUNTING = new ArrayList<>();
    private static final List<Runnable> NEXT = new ArrayList<>();

    private final Map<UUID, Vessel> vessels = new LinkedHashMap<>();

    public static Fleet get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(new Factory<>(Fleet::new, Fleet::load, null), NAME);
    }

    public Collection<Vessel> all() {
        return List.copyOf(vessels.values());
    }

    @Nullable
    public Vessel byId(UUID id) {
        return vessels.get(id);
    }

    Vessel create() {
        Vessel v = new Vessel(UUID.randomUUID());
        vessels.put(v.id, v);
        setDirty();
        return v;
    }

    /** Forgets a machine that is gone; its plot is used again. */
    void retire(Vessel v) {
        vessels.remove(v.id);
        setDirty();
    }

    /** The vessel whose inside {@code pos} is in. */
    public static Optional<Vessel> at(Level level, BlockPos pos) {
        if (!level.dimension().equals(DIMENSION) || level.getServer() == null) {
            return Optional.empty();
        }
        int spacing = TeselectaTuning.get().inside().spacing();
        int plot = Math.floorDiv(pos.getX() + spacing / 4, spacing);
        return get(level.getServer()).vessels.values().stream().filter(v -> v.plot == plot).findFirst();
    }

    private static Vec3 inside(Vessel v, BlockPos offset) {
        return Vec3.atBottomCenterOf(v.corner().offset(offset));
    }

    private static AABB bounds(ServerLevel level, Vessel v) {
        var size = level.getStructureManager().get(TeselectaTuning.get().inside().structure())
                .map(StructureTemplate::getSize).orElse(net.minecraft.core.Vec3i.ZERO);
        return AABB.encapsulatingFullBlocks(v.corner(), v.corner().offset(size));
    }

    /** Builds the inside if it has none; empty when the dimension or the structure is missing. */
    public Optional<ServerLevel> ensure(MinecraftServer server, Vessel v) {
        ServerLevel level = server.getLevel(DIMENSION);
        if (level == null) {
            TardisRB.LOG.error("[teselecta] dimension {} is missing", DIMENSION.location());
            return Optional.empty();
        }
        if (v.plot >= 0) {
            return Optional.of(level);
        }
        TeselectaTuning.Inside t = TeselectaTuning.get().inside();
        Optional<StructureTemplate> room = level.getStructureManager().get(t.structure());
        if (room.isEmpty()) {
            TardisRB.LOG.error("[teselecta] structure {} is missing", t.structure());
            return Optional.empty();
        }
        Set<Integer> used = new HashSet<>();
        vessels.values().forEach(o -> used.add(o.plot));
        int plot = 0;
        while (used.contains(plot)) {
            plot++;
        }
        v.plot = plot;
        setDirty();
        for (Entity left : level.getEntities((Entity) null, bounds(level, v), e -> !(e instanceof Player))) {
            left.discard(); // from the plot's last machine
        }
        room.get().placeInWorld(level, v.corner(), v.corner(), new StructurePlaceSettings(), level.getRandom(),
                Block.UPDATE_CLIENTS);
        if (v.machine(server).map(m -> m.crew() == Teselecta.Crew.JUSTICE).orElse(false)) {
            if (v.crew.isEmpty()) {
                muster(v);
            }
            for (TeselectaTuning.Post post : TeselectaTuning.get().crew().posts()) {
                Member m = v.crew.get(post.id());
                if (m != null) {
                    station(level, v, post, m);
                }
            }
        }
        return Optional.of(level);
    }

    // ---- the crew

    /** Fills every post with a Justice Department officer; they take shape when the inside is first needed. */
    void muster(Vessel v) {
        for (TeselectaTuning.Post post : TeselectaTuning.get().crew().posts()) {
            v.crew.put(post.id(), Member.officer(UUID.randomUUID()));
        }
        setDirty();
    }

    @Nullable
    private static JusticeOfficer station(ServerLevel level, Vessel v, TeselectaTuning.Post post, Member m) {
        JusticeOfficer o = TeselectaContent.OFFICER.get().create(level);
        if (o != null) {
            Vec3 p = inside(v, post.at());
            o.setUUID(m.officer);
            o.setPost(post.id());
            o.moveTo(p.x, p.y, p.z, 0, 0);
            level.addFreshEntity(o);
        }
        return o;
    }

    /** Whether {@code who} could join a crew at all: people of the worlds round here, and whatever a pack adds. */
    static boolean hireable(LivingEntity who) {
        return who.getType().is(TeselectaContent.RECRUITS) || People.of(who).isPresent();
    }

    /** Whether {@code who} takes {@code host}'s word: a colonist answers to their own leader. */
    static boolean follows(Optional<Person> who, Player host) {
        return host.isCreative() || who.flatMap(Person::leader).map(host.getUUID()::equals).orElse(true);
    }

    static Optional<TeselectaTuning.Post> freePost(Vessel v) {
        return TeselectaTuning.get().crew().posts().stream()
                .filter(p -> p.hired() && !v.crew.containsKey(p.id())).findFirst();
    }

    /** Takes {@code mob} into the first free post; null when there is none. They keep their own looks. */
    @Nullable
    JusticeOfficer hire(Vessel v, Mob mob) {
        TeselectaTuning.Post free = freePost(v).orElse(null);
        ServerLevel level = free == null ? null : ensure(mob.getServer(), v).orElse(null);
        if (level == null) {
            return null;
        }
        UUID person = People.of(mob).map(Person::id).orElse(null);
        CompoundTag was = person == null ? new CompoundTag() : null;
        if (person == null ? !mob.save(was) : !People.hold(mob.getServer(), person, new Hold("teselecta.held.crew", false))) {
            return null;
        }
        Member m = new Member(UUID.randomUUID(), was, person);
        v.crew.put(free.id(), m);
        JusticeOfficer o = body(level, m.officer, free.id(), mob,
                mob.level() == level ? mob.position() : inside(v, TeselectaTuning.get().inside().receiver()));
        mob.discard();
        changed(v);
        return o;
    }

    /** Someone aboard who isn't themselves outside any more, looking like {@code who}. */
    private static JusticeOfficer body(ServerLevel level, UUID id, String post, LivingEntity who, Vec3 at) {
        level.getChunk(BlockPos.containing(at));
        JusticeOfficer o = TeselectaContent.OFFICER.get().create(level);
        o.setUUID(id);
        o.setPost(post);
        o.moveTo(at.x, at.y, at.z, who.getYRot(), 0);
        Disguises.of(who).ifPresent(d -> Disguises.apply(o, d));
        o.setCustomName(People.of(who).map(Person::name).orElse(who.getCustomName()));
        level.addFreshEntity(o);
        return o;
    }

    /** Brings a person aboard against their will, or at least without a post: their colony is told they are gone. */
    private boolean capture(LivingEntity who, UUID person, Vessel v, ServerLevel level, Vec3 at) {
        if (!People.hold(who.getServer(), person, new Hold("teselecta.held.captive", false))) {
            return false;
        }
        UUID body = UUID.randomUUID();
        v.captives.put(body, person);
        body(level, body, JusticeOfficer.CAPTIVE, who, at);
        who.discard();
        changed(v);
        return true;
    }

    /** Gives a captive a post; false when none is free. */
    boolean enlist(Vessel v, JusticeOfficer captive) {
        TeselectaTuning.Post free = freePost(v).orElse(null);
        UUID person = free == null ? null : v.captives.remove(captive.getUUID());
        if (person == null) {
            return false;
        }
        v.crew.put(free.id(), new Member(captive.getUUID(), null, person));
        captive.setPost(free.id());
        changed(v);
        return true;
    }

    /** Whether any ship has this person aboard. */
    boolean holds(UUID person) {
        return vessels.values().stream().anyMatch(v -> v.captives.containsValue(person)
                || v.crew.values().stream().anyMatch(m -> person.equals(m.person)));
    }

    private void changed(Vessel v) {
        v.skills.clear();
        setDirty();
        Conn.crewChanged(ServerLifecycleHooks.getCurrentServer(), v);
    }

    /** Lets a hired hand or a captive go: a creature is what it was, a person is set down outside to go home. */
    void dismiss(Vessel v, JusticeOfficer officer) {
        String post = v.postOf(officer.getUUID());
        Member m = post == null ? null : v.crew.remove(post);
        UUID captive = v.captives.remove(officer.getUUID());
        if (captive != null) {
            m = new Member(officer.getUUID(), null, captive);
        }
        officer.discard();
        if (m != null) {
            if (m.person != null) {
                release(v, m, captive != null);
            } else {
                restore(m, (ServerLevel) officer.level(), officer.position());
            }
        }
        changed(v);
    }

    /** Back outside, beside the machine. */
    private static void release(Vessel v, Member m, boolean rescued) {
        ServerLevel outside = ServerLifecycleHooks.getCurrentServer().getLevel(v.dimension);
        if (outside == null) {
            return; // nobody holds them any more: their colony takes them home
        }
        if (m.person != null) {
            outside.getChunk(BlockPos.containing(v.at));
            People.giveBack(outside, m.person, v.at, 0, rescued);
        } else {
            restore(m, outside, v.at);
        }
    }

    private static void restore(Member m, ServerLevel level, Vec3 at) {
        if (m.was != null) {
            net.minecraft.world.entity.EntityType.create(m.was, level).ifPresent(e -> {
                e.moveTo(at.x, at.y, at.z, e.getYRot(), 0);
                e.setDeltaMovement(Vec3.ZERO);
                level.addFreshEntity(e);
            });
        }
    }

    /** Moves an officer to the next post a crew of this kind has, changing places with whoever is there. */
    void reassign(Vessel v, JusticeOfficer officer) {
        List<TeselectaTuning.Post> posts = TeselectaTuning.get().crew().posts().stream()
                .filter(TeselectaTuning.Post::hired).toList();
        String from = v.postOf(officer.getUUID());
        if (from == null || posts.isEmpty()) {
            return;
        }
        int i = 0;
        while (i < posts.size() && !posts.get(i).id().equals(from)) {
            i++;
        }
        String to = posts.get((i + 1) % posts.size()).id();
        Member mine = v.crew.remove(from);
        Member theirs = v.crew.put(to, mine);
        officer.setPost(to);
        if (theirs != null) {
            v.crew.put(from, theirs);
            if (((ServerLevel) officer.level()).getEntity(theirs.officer) instanceof JusticeOfficer other) {
                other.setPost(from);
            }
        }
        changed(v);
    }

    /** An officer died: nobody does their work. A colonist who dies aboard is dead at home too. */
    void lost(JusticeOfficer officer, String cause) {
        at(officer.level(), officer.blockPosition()).ifPresent(v -> {
            String post = v.postOf(officer.getUUID());
            Member m = post == null ? null : v.crew.remove(post);
            UUID person = m == null ? v.captives.remove(officer.getUUID()) : m.person;
            if (person != null) {
                People.died(officer.getServer(), person, cause);
            }
            changed(v);
        });
    }

    /** Brings someone aboard, to the receiving bay. */
    public boolean enter(LivingEntity who, Vessel v) {
        MinecraftServer server = who.getServer();
        Optional<ServerLevel> level = server == null ? Optional.empty() : ensure(server, v);
        if (level.isEmpty()) {
            return false;
        }
        who.stopRiding();
        Vec3 p = inside(v, TeselectaTuning.get().inside().receiver());
        for (Vec3 step : List.of(Vec3.ZERO, new Vec3(2, 0, 0), new Vec3(-2, 0, 0), new Vec3(0, 0, -2))) {
            // beside whoever is still on the plate, not face to face inside them
            if (level.get().getEntitiesOfClass(LivingEntity.class, new net.minecraft.world.phys.AABB(p.add(step),
                    p.add(step).add(0, 1, 0)).inflate(0.5, 0, 0.5)).isEmpty()) {
                p = p.add(step);
                break;
            }
        }
        UUID person = who instanceof Player ? null : People.of(who).map(Person::id).orElse(null);
        if (person != null && capture(who, person, v, level.get(), p)) {
            level.get().playSound(null, p.x, p.y, p.z, TeselectaSounds.RECEIVE.get(), SoundSource.BLOCKS, 1, 1);
            return true;
        }
        LivingEntity there = move(who, level.get(), p, 180);
        level.get().playSound(null, p.x, p.y, p.z, TeselectaSounds.RECEIVE.get(), SoundSource.BLOCKS, 1, 1);
        if (there instanceof ServerPlayer player) {
            player.displayClientMessage(Component.translatable(cleared(player, v) ? "teselecta.aboard"
                    : "teselecta.aboard_captive"), false);
        } else if (there instanceof Mob mob) {
            mob.setPersistenceRequired();
        }
        return true;
    }

    /** {@link #enter} the proper way: shrunk and drawn in by the beam. */
    public boolean beamAboard(LivingEntity who, Teselecta m) {
        Vessel v = m.vessel();
        return TractorBeam.in(m, who, 1, () -> enter(who, v)) || enter(who, v);
    }

    /** Out by the beam, set down beside the machine; at once when it isn't loaded. */
    public void beamOut(LivingEntity who, Vessel v) {
        Teselecta m = v.machine(who.getServer()).filter(x -> !x.offline()).orElse(null);
        if (m == null) {
            leave(who, v);
            return;
        }
        ServerLevel level = (ServerLevel) m.level();
        Vec3 to = beside(level, m.position(), who);
        scale(who, TeselectaTuning.get().weapons().shrinkTo());
        TractorBeam.out(m, move(who, level, m.getEyePosition(), m.getYHeadRot()), to);
    }

    /** Puts someone aboard back outside, beside the machine (where it last was, if it isn't loaded). */
    public void leave(Entity who, Vessel v) {
        MinecraftServer server = who.getServer();
        ServerLevel level = server.getLevel(v.dimension);
        Vec3 p = v.at;
        if (level == null) {
            level = server.overworld();
            p = Vec3.atBottomCenterOf(level.getSharedSpawnPos());
        }
        move(who, level, beside(level, p, who), who.getYRot());
    }

    /** A free spot next to {@code at}, or {@code at} itself. */
    private static Vec3 beside(ServerLevel level, Vec3 at, Entity who) {
        level.getChunk(BlockPos.containing(at));
        for (int up = 0; up <= 1; up++) {
            for (int i = 0; i < 8; i++) {
                double a = i * Math.PI / 4;
                Vec3 p = at.add(Math.cos(a) * 1.4, up, Math.sin(a) * 1.4);
                if (level.noCollision(who.getDimensions(who.getPose()).makeBoundingBox(p))
                        && !level.getBlockState(BlockPos.containing(p).below()).isAir()) {
                    return p;
                }
            }
        }
        return at;
    }

    /** Moves anything anywhere; players without a loading screen. Returns it as it is there. */
    @SuppressWarnings("unchecked")
    private static <E extends Entity> E move(E who, ServerLevel to, Vec3 p, float yaw) {
        who.stopRiding();
        if (who.level() == to) {
            who.teleportTo(p.x, p.y, p.z);
            return who;
        }
        if (who instanceof ServerPlayer player && player.connection != null) {
            PortalAPI.teleportEntity(player, to, p);
            return who;
        }
        Entity there = who.changeDimension(
                new DimensionTransition(to, p, Vec3.ZERO, yaw, 0, DimensionTransition.DO_NOTHING));
        return there == null ? who : (E) there;
    }

    /** Whether {@code who} may be aboard: crew, the machine's own people, or anyone with a wristband. */
    public static boolean cleared(LivingEntity who, @Nullable Vessel v) {
        if (who instanceof JusticeOfficer o && !o.captive() || who instanceof Antibody || who instanceof Teselecta) {
            return true;
        }
        if (who instanceof Player p) {
            return p.isCreative() || p.isSpectator() || v != null && v.allows(p.getUUID())
                    || p.getInventory().hasAnyMatching(s -> s.is(TeselectaContent.WRISTBAND.get()));
        }
        return who.isHolding(TeselectaContent.WRISTBAND.get()) || v != null && v.captain != null && guest(who, v);
    }

    /** Someone who could be hired, in the company of whoever's ship it is: there is time to talk it over. */
    private static boolean guest(LivingEntity who, Vessel v) {
        return (who instanceof JusticeOfficer || who.getType().is(TeselectaContent.RECRUITS)) && who.level().players().stream()
                .anyMatch(p -> v.allows(p.getUUID()) && p.distanceToSqr(who) < 64);
    }

    /** Everyone aboard. */
    public List<LivingEntity> aboard(MinecraftServer server, Vessel v) {
        ServerLevel level = server.getLevel(DIMENSION);
        return level == null || v.plot < 0 ? List.of()
                : level.getEntitiesOfClass(LivingEntity.class, bounds(level, v).inflate(2), LivingEntity::isAlive);
    }

    /** Everybody out: officers home, anyone else beside the machine. */
    public void evacuate(Vessel v, Component why) {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        ServerLevel level = server.getLevel(DIMENSION);
        for (LivingEntity e : aboard(server, v)) {
            if (e instanceof JusticeOfficer || e instanceof Antibody) {
                level.sendParticles(net.minecraft.core.particles.ParticleTypes.END_ROD, e.getX(), e.getY(0.5),
                        e.getZ(), 12, 0.2, 0.5, 0.2, 0.05);
                e.discard();
            } else {
                if (e instanceof ServerPlayer p) {
                    p.displayClientMessage(why, false);
                }
                leave(e, v);
            }
        }
        // hired hands come from the record: the inside may not be loaded
        List<Member> hired = v.crew.values().stream().filter(Member::hired).toList();
        List<UUID> freed = List.copyOf(v.captives.values());
        v.crew.clear();
        v.captives.clear();
        hired.forEach(m -> release(v, m, false));
        freed.forEach(id -> release(v, new Member(id, null, id), true));
        changed(v);
        if (level != null && v.plot >= 0) {
            EyeWindows.close(level, v.id);
        }
    }

    /** Puts {@code stack} on the receiving bay's plate; false when there is no inside to put it in. */
    boolean stow(Vessel v, ItemStack stack) {
        ServerLevel level = ensure(ServerLifecycleHooks.getCurrentServer(), v).orElse(null);
        if (level == null || stack.isEmpty()) {
            return false;
        }
        Vec3 p = inside(v, TeselectaTuning.get().inside().receiver());
        level.getChunk(BlockPos.containing(p));
        ItemEntity there = new ItemEntity(level, p.x, p.y + 0.4, p.z, stack, 0, 0.1, 0);
        there.setDefaultPickUpDelay();
        return level.addFreshEntity(there);
    }

    // ---- the controls

    /** From the helm inside to the controls; back to the helm on letting go. */
    public void takeHelm(ServerPlayer player, Vessel v) {
        Optional<Teselecta> machine = v.machine(player.server);
        if (machine.isEmpty() || machine.get().offline()) {
            player.displayClientMessage(Component.translatable("teselecta.helm_dead"), true);
            return;
        }
        if (machine.get().isVehicle()) {
            player.displayClientMessage(Component.translatable("teselecta.helm_taken"), true);
            return;
        }
        Teselecta m = machine.get();
        if (!player.isCreative() && !Conn.whole(v)) {
            Conn.sit(player, v, m);
            return;
        }
        player.getPersistentData().putUUID(HELM, v.id);
        move(player, (ServerLevel) m.level(), m.position(), m.getYRot());
        MOUNTING.add(new Pending(player, v.id, new int[1]));
    }

    /** A pilot let go: one who came from the helm goes back to it. */
    void leftControls(ServerPlayer pilot, Teselecta machine) {
        if (!pilot.getPersistentData().hasUUID(HELM) || pilot.hasDisconnected()) {
            return;
        }
        Vessel v = byId(pilot.getPersistentData().getUUID(HELM));
        pilot.getPersistentData().remove(HELM);
        if (v == null || machine.offline() || pilot.isDeadOrDying()) {
            return;
        }
        // a tick later: the client must be off the machine before it changes world
        NEXT.add(() -> {
            ServerLevel level = pilot.server.getLevel(DIMENSION);
            if (level != null && v.plot >= 0 && !pilot.hasDisconnected()) {
                move(pilot, level, inside(v, TeselectaTuning.get().inside().helm().south()), 180);
            }
        });
    }

    // ---- the miniaturiser

    static boolean isShrinking(@Nullable Entity e) {
        return e != null && TractorBeam.on(e) != null || SHRINKING.stream().anyMatch(s -> s.target == e);
    }

    static boolean canShrink(LivingEntity target) {
        double max = TeselectaTuning.get().weapons().maxVictimSize();
        return !target.getType().is(TeselectaContent.NOT_MINIATURISED) && !(target instanceof Teselecta)
                && !target.level().dimension().equals(DIMENSION) && target.getBbHeight() <= max
                && target.getBbWidth() <= max && !(target instanceof Player p && (p.isCreative() || p.isSpectator()));
    }

    static void shrink(Teselecta by, LivingEntity target) {
        target.stopRiding();
        target.ejectPassengers();
        SHRINKING.add(new Shrinking(by, target, new int[1]));
    }

    static void scale(LivingEntity target, double factor) {
        AttributeInstance a = target.getAttribute(Attributes.SCALE);
        if (a == null) {
            return;
        }
        if (factor >= 1) {
            a.removeModifier(SHRINK);
        } else {
            a.addOrUpdateTransientModifier(new AttributeModifier(SHRINK, factor - 1,
                    AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        }
    }

    private static void tickShrinking() {
        TeselectaTuning.Weapons t = TeselectaTuning.get().weapons();
        for (Shrinking s : List.copyOf(SHRINKING)) {
            boolean lost = s.by.isRemoved() || s.by.offline() || !s.target.isAlive()
                    || s.target.level() != s.by.level() || s.by.distanceTo(s.target) > t.shrinkRange() * 1.5
                    || !s.by.hasLineOfSight(s.target);
            if (lost) {
                SHRINKING.remove(s);
                scale(s.target, 1);
                s.by.setScanTarget(null);
                continue;
            }
            float f = (float) ++s.ticks[0] / Math.max(1, t.shrinkTicks());
            s.target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 10, 2, false, false));
            scale(s.target, 1 - f * (1 - t.shrinkTo() * 4)); // the beam does the rest
            if (f >= 1) {
                SHRINKING.remove(s);
                Vessel v = s.by.vessel();
                Runnable aboard = () -> {
                    s.by.setScanTarget(null);
                    get(s.by.getServer()).enter(s.target, v);
                };
                if (!TractorBeam.in(s.by, s.target, (float) t.shrinkTo() * 4, aboard)) {
                    scale(s.target, 1);
                    aboard.run();
                }
            }
        }
    }

    // ---- every tick

    static void tick(MinecraftServer server) {
        List<Runnable> now = List.copyOf(NEXT);
        NEXT.clear();
        now.forEach(Runnable::run);
        tickShrinking();
        TractorBeam.tickWaiting();
        Fleet fleet = get(server);
        for (Iterator<Pending> it = MOUNTING.iterator(); it.hasNext();) {
            Pending p = it.next();
            Vessel v = fleet.byId(p.vessel);
            Optional<Teselecta> m = v == null ? Optional.empty() : v.machine(server);
            boolean seated = m.isPresent() && p.player.level() == m.get().level() && p.tries[0] > 1
                    && m.get().board(p.player);
            if (seated || p.player.hasDisconnected() || ++p.tries[0] > 40) {
                it.remove();
            }
        }
        ServerLevel level = server.getLevel(DIMENSION);
        if (level == null || level.players().isEmpty()) {
            return;
        }
        Set<Vessel> occupied = new HashSet<>();
        for (ServerPlayer p : level.players()) {
            at(level, p.blockPosition()).ifPresent(occupied::add);
        }
        for (Vessel v : occupied) {
            if (server.getTickCount() % 20 == 0) {
                fleet.attend(level, v);
            }
            v.machine(server).ifPresent(m -> m.controls().hold());
            EyeWindows.tick(level, v);
        }
    }

    /** Looks after a vessel with somebody aboard: keeps its machine loaded and its antibodies at strength. */
    private void attend(ServerLevel level, Vessel v) {
        ServerLevel outside = level.getServer().getLevel(v.dimension);
        if (outside != null) {
            ChunkPos c = new ChunkPos(BlockPos.containing(v.at));
            outside.getChunkSource().addRegionTicket(TICKET, c, 3, c);
        }
        TeselectaTuning.Inside t = TeselectaTuning.get().inside();
        boolean offline = v.machine(level.getServer()).map(Teselecta::offline).orElse(false);
        if (!v.antibodies || offline || t.docks().isEmpty() || level.getServer().getTickCount() < v.nextAntibody) {
            return;
        }
        List<LivingEntity> aboard = aboard(level.getServer(), v);
        boolean intruder = aboard.stream().anyMatch(e -> !cleared(e, v));
        long guards = aboard.stream().filter(e -> e instanceof Antibody).count();
        if (intruder && guards < t.antibodies() + v.gives(TeselectaTuning.Post.ANTIBODIES)) {
            Antibody a = TeselectaContent.ANTIBODY.get().create(level);
            if (a != null) {
                Vec3 p = inside(v, t.docks().get(level.random.nextInt(t.docks().size())));
                a.moveTo(p.x, p.y, p.z, 0, 0);
                level.addFreshEntity(a);
                level.playSound(null, p.x, p.y, p.z, SoundEvents.VAULT_OPEN_SHUTTER, SoundSource.HOSTILE, 1, 1.2F);
            }
            v.nextAntibody = level.getServer().getTickCount() + (guards == 0 ? 40 : t.antibodyEvery());
        }
    }

    /** What falls from someone killed aboard lands outside, by the machine: nothing leaves with the ship. */
    static boolean dropOutside(LivingEntity dead, Collection<ItemEntity> drops) {
        Optional<Vessel> v = at(dead.level(), dead.blockPosition());
        ServerLevel outside = v.map(x -> dead.getServer().getLevel(x.dimension)).orElse(null);
        if (outside == null) {
            return false;
        }
        Vec3 p = beside(outside, v.get().at, dead);
        for (ItemEntity i : drops) {
            ItemEntity there = new ItemEntity(outside, p.x, p.y + 0.5, p.z, i.getItem().copy());
            there.setDefaultPickUpDelay();
            outside.addFreshEntity(there);
        }
        return true;
    }

    static void forgetRun() {
        SHRINKING.clear();
        MOUNTING.clear();
        NEXT.clear();
        Conn.forgetRun();
        TractorBeam.forgetRun();
        EyeWindows.forgetRun();
    }

    private static Fleet load(CompoundTag tag, HolderLookup.Provider lookup) {
        Fleet f = new Fleet();
        for (Tag t : tag.getList("vessels", Tag.TAG_COMPOUND)) {
            CompoundTag c = (CompoundTag) t;
            Vessel v = new Vessel(c.getUUID("id"));
            v.plot = c.getInt("plot");
            ResourceLocation dim = ResourceLocation.tryParse(c.getString("dimension"));
            if (dim != null) {
                v.dimension = ResourceKey.create(Registries.DIMENSION, dim);
            }
            v.at = new Vec3(c.getDouble("x"), c.getDouble("y"), c.getDouble("z"));
            v.machine = c.hasUUID("machine") ? c.getUUID("machine") : null;
            v.captain = c.hasUUID("captain") ? c.getUUID("captain") : null;
            v.antibodies = c.getBoolean("antibodies");
            c.getList("allowed", Tag.TAG_INT_ARRAY).forEach(a -> v.allowed.add(NbtUtils.loadUUID(a)));
            for (Tag o : c.getList("crew", Tag.TAG_COMPOUND)) {
                CompoundTag m = (CompoundTag) o;
                v.crew.put(m.getString("post"), new Member(m.getUUID("officer"),
                        m.contains("was") ? m.getCompound("was") : null,
                        m.hasUUID("person") ? m.getUUID("person") : null));
            }
            for (Tag o : c.getList("captives", Tag.TAG_COMPOUND)) {
                CompoundTag m = (CompoundTag) o;
                v.captives.put(m.getUUID("body"), m.getUUID("person"));
            }
            f.vessels.put(v.id, v);
        }
        return f;
    }

    /** Where a machine is changes all the time, so this is saved with every autosave. */
    @Override
    public boolean isDirty() {
        return super.isDirty() || !vessels.isEmpty();
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider lookup) {
        ListTag list = new ListTag();
        for (Vessel v : vessels.values()) {
            CompoundTag c = new CompoundTag();
            c.putUUID("id", v.id);
            c.putInt("plot", v.plot);
            c.putString("dimension", v.dimension.location().toString());
            c.putDouble("x", v.at.x);
            c.putDouble("y", v.at.y);
            c.putDouble("z", v.at.z);
            if (v.machine != null) {
                c.putUUID("machine", v.machine);
            }
            if (v.captain != null) {
                c.putUUID("captain", v.captain);
            }
            c.putBoolean("antibodies", v.antibodies);
            ListTag allowed = new ListTag();
            v.allowed.forEach(a -> allowed.add(NbtUtils.createUUID(a)));
            c.put("allowed", allowed);
            ListTag crew = new ListTag();
            v.crew.forEach((post, m) -> {
                CompoundTag o = new CompoundTag();
                o.putString("post", post);
                o.putUUID("officer", m.officer);
                if (m.was != null) {
                    o.put("was", m.was);
                }
                if (m.person != null) {
                    o.putUUID("person", m.person);
                }
                crew.add(o);
            });
            c.put("crew", crew);
            ListTag captives = new ListTag();
            v.captives.forEach((body, person) -> {
                CompoundTag o = new CompoundTag();
                o.putUUID("body", body);
                o.putUUID("person", person);
                captives.add(o);
            });
            c.put("captives", captives);
            list.add(c);
        }
        tag.putInt("dataVersion", VERSION);
        tag.put("vessels", list);
        return tag;
    }
}
