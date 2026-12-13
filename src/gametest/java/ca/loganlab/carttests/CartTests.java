package ca.loganlab.carttests;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.minecart.AbstractMinecart;
import net.minecraft.world.entity.vehicle.minecart.NewMinecartBehavior;
import net.minecraft.world.entity.vehicle.minecart.OldMinecartBehavior;
import net.minecraft.world.level.GameType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DetectorRailBlock;
import net.minecraft.world.level.block.RailBlock;
import net.minecraft.world.level.block.state.properties.RailShape;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.MinecartCollisionContext;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBundlePacket;
import net.minecraft.network.protocol.game.ClientboundEntityPositionSyncPacket;
import net.minecraft.network.protocol.game.ClientboundMoveEntityPacket;
import net.minecraft.network.protocol.game.ClientboundMoveMinecartPacket;
import net.minecraft.server.level.ServerEntity;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.UpdateInterval;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

public class CartTests {
    @GameTest
    public void anvilNameSurvivesPlacement(GameTestHelper h) {
        track(h).discard();
        ItemStack item = new ItemStack(Items.MINECART);
        item.set(DataComponents.CUSTOM_NAME, Component.literal("#fast"));
        var pos = h.absolutePos(new BlockPos(1, 1, 1));
        // MinecartItem and dispensers both use this factory to transfer item components.
        var cart = AbstractMinecart.createMinecart(h.getLevel(), pos.getX() + 0.5, pos.getY(),
                pos.getZ() + 0.5, EntitySpawnReason.DISPENSER, item, null);
        h.assertTrue(cart != null && cart.getCustomName() != null
                && "#fast".equals(cart.getCustomName().getString()), "placed cart must inherit anvil name");
        h.getLevel().addFreshEntity(cart);
        h.startSequence().thenIdle(2).thenExecute(() ->
            h.assertTrue(cart.getBehavior() instanceof NewMinecartBehavior, "placed empty named cart must opt in")
        ).thenSucceed();
    }

    @GameTest
    public void fastNameOptsInRegardlessOfPassenger(GameTestHelper h) {
        var cart = track(h);
        var pig = h.spawn(EntityTypes.PIG, new BlockPos(1, 2, 1));
        cart.setCustomName(Component.literal("#fast"));
        h.startSequence().thenIdle(2).thenExecute(() -> {
            h.assertTrue(cart.getBehavior() instanceof NewMinecartBehavior, "named empty cart uses improved physics");
            pig.startRiding(cart, true, false);
        }).thenIdle(2).thenExecute(() -> {
            h.assertTrue(cart.getBehavior() instanceof NewMinecartBehavior, "named mob cart uses improved physics");
            cart.setCustomName(null);
        }).thenIdle(2).thenExecute(() -> {
            h.assertTrue(cart.getBehavior() instanceof OldMinecartBehavior, "removing name restores vanilla");
            cart.setCustomName(Component.literal("#fast"));
        }).thenIdle(2).thenExecute(() -> {
            h.assertTrue(cart.getBehavior() instanceof NewMinecartBehavior, "renaming opts in again");
            pig.stopRiding();
            pig.discard();
        }).thenIdle(2).thenExecute(() -> {
            h.assertTrue(cart.getBehavior() instanceof NewMinecartBehavior, "named cart keeps improved physics after dismount");
            cart.setCustomName(null);
        }).thenIdle(2).thenExecute(() ->
            h.assertTrue(cart.getBehavior() instanceof OldMinecartBehavior, "removing name from empty cart restores vanilla")
        ).thenSucceed();
    }

    @GameTest
    public void similarNamesAndNamedStorageCartsStayVanilla(GameTestHelper h) {
        var cart = track(h);
        var pig = h.spawn(EntityTypes.PIG, new BlockPos(1, 2, 1));
        pig.startRiding(cart, true, false);
        cart.setCustomName(Component.literal("#Fast"));
        var hopper = h.spawn(EntityTypes.HOPPER_MINECART, new BlockPos(4, 1, 1));
        var chest = h.spawn(EntityTypes.CHEST_MINECART, new BlockPos(6, 1, 1));
        hopper.setCustomName(Component.literal("#fast"));
        chest.setCustomName(Component.literal("#fast"));
        h.startSequence().thenIdle(2).thenExecute(() -> {
            for (var c : new AbstractMinecart[]{cart, hopper, chest}) {
                h.assertTrue(c.getBehavior() instanceof OldMinecartBehavior, "only exact name on regular carts opts in");
            }
            cart.setCustomName(Component.literal("transport #fast"));
        }).thenIdle(2).thenExecute(() ->
            h.assertTrue(cart.getBehavior() instanceof OldMinecartBehavior, "name must match completely")
        ).thenSucceed();
    }

    @GameTest
    public void boardingAndDismounting(GameTestHelper h) {
        var cart = track(h);
        Player player = h.makeMockPlayer(GameType.SURVIVAL);
        h.startSequence()
            .thenExecute(() -> h.assertTrue(cart.getBehavior() instanceof OldMinecartBehavior, "starts vanilla"))
            .thenExecute(() -> player.startRiding(cart, true, false))
            .thenIdle(2)
            .thenExecute(() -> h.assertTrue(cart.getBehavior() instanceof NewMinecartBehavior, "player selects new physics"))
            .thenExecute(player::stopRiding)
            .thenIdle(2)
            .thenExecute(() -> h.assertTrue(cart.getBehavior() instanceof OldMinecartBehavior, "empty returns to old physics"))
            .thenExecute(() -> player.startRiding(cart, true, false))
            .thenIdle(2)
            .thenExecute(() -> h.assertTrue(cart.getBehavior() instanceof NewMinecartBehavior, "can board again"))
            .thenSucceed();
    }

    @GameTest
    public void mobAndStorageCartsStayVanilla(GameTestHelper h) {
        var cart = track(h);
        var pig = h.spawn(EntityTypes.PIG, new BlockPos(1, 2, 1));
        pig.startRiding(cart, true, false);
        var hopper = h.spawn(EntityTypes.HOPPER_MINECART, new BlockPos(4, 1, 1));
        var chest = h.spawn(EntityTypes.CHEST_MINECART, new BlockPos(6, 1, 1));
        h.startSequence().thenIdle(3).thenExecute(() -> {
            for (var c : new AbstractMinecart[]{cart, hopper, chest}) {
                h.assertTrue(c.getBehavior() instanceof OldMinecartBehavior, "non-player cart changed physics");
            }
        }).thenSucceed();
    }

    @GameTest
    public void defaultRuleAndNoMultiplier(GameTestHelper h) {
        h.assertTrue(!AbstractMinecart.useExperimentalMovement(h.getLevel()), "test must run with experiment off");
        h.assertTrue(h.getLevel().getGameRules().get(GameRules.MAX_MINECART_SPEED) == 8, "vanilla default is 8");
        var cart = track(h);
        h.makeMockPlayer(GameType.SURVIVAL).startRiding(cart, true, false);
        double[] x = new double[1];
        h.startSequence().thenIdle(2).thenExecute(() -> {
            cart.setDeltaMovement(new Vec3(2, 0, 0));
            x[0] = cart.getX();
        }).thenIdle(2).thenExecute(() -> {
            double distance = cart.getX() - x[0];
            h.assertTrue(distance > 0.3 && distance <= 0.81, "default cap should move <= 0.8 blocks in two ticks: " + distance);
            h.assertTrue(((NewMinecartBehavior) cart.getBehavior()).lerpSteps.isEmpty(), "unused packets must not accumulate");
        }).thenSucceed();
    }

    @GameTest(environment = "player-cart-physics-test:fast")
    public void gameruleControlsOnlyPlayerCart(GameTestHelper h) {
        var cart = track(h);
        Player player = h.makeMockPlayer(GameType.SURVIVAL);
        player.startRiding(cart, true, false);
        double[] x = new double[1];
        h.startSequence().thenIdle(2).thenExecute(() -> {
            cart.setDeltaMovement(new Vec3(2, 0, 0)); x[0] = cart.getX();
        }).thenIdle(1).thenExecute(() -> {
            double distance = cart.getX() - x[0];
            h.assertTrue(distance > 0.8 && distance <= 1.21, "24 bps travel: " + distance);
            player.stopRiding();
        }).thenIdle(1).thenExecute(() -> {
            cart.setDeltaMovement(new Vec3(2, 0, 0)); x[0] = cart.getX();
        }).thenIdle(1).thenExecute(() -> {
            double distance = cart.getX() - x[0];
            h.assertTrue(distance >= 0 && distance <= 0.41, "empty cart retains vanilla cap: " + distance);
        }).thenSucceed();
    }

    @GameTest
    public void detectorWorks(GameTestHelper h) {
        var cart = track(h);
        var detector = new BlockPos(3, 1, 1);
        h.setBlock(detector, Blocks.DETECTOR_RAIL.defaultBlockState().setValue(DetectorRailBlock.SHAPE, RailShape.EAST_WEST));
        h.makeMockPlayer(GameType.SURVIVAL).startRiding(cart, true, false);
        cart.setDeltaMovement(new Vec3(0.4, 0, 0));
        h.startSequence().thenWaitUntil(() -> h.assertBlockProperty(detector, DetectorRailBlock.POWERED, true)).thenSucceed();
    }

    @GameTest
    public void selectedPhysicsCollidesLikeExperiment(GameTestHelper h) {
        var cart = track(h);
        var plain = h.spawn(EntityTypes.MINECART, new BlockPos(5, 1, 1));
        cart.setCustomName(Component.literal("#fast"));
        h.startSequence().thenIdle(2).thenExecute(() -> {
            h.assertTrue(CollisionContext.of(cart) instanceof MinecartCollisionContext, "opted-in cart uses experimental collision");
            h.assertFalse(CollisionContext.of(plain) instanceof MinecartCollisionContext, "vanilla cart keeps regular collision");
        }).thenSucceed();
    }

    @GameTest
    public void vanillaClientsGetRegularMovementPackets(GameTestHelper h) {
        var cart = track(h);
        cart.setCustomName(Component.literal("#fast"));
        List<Packet<?>> sent = new ArrayList<>();
        ServerEntity.Synchronizer capture = new ServerEntity.Synchronizer() {
            @Override public void sendToTrackingPlayers(Packet<? super ClientGamePacketListener> packet) { sent.add(packet); }
            @Override public void sendToTrackingPlayersAndSelf(Packet<? super ClientGamePacketListener> packet) { sent.add(packet); }
            @Override public void sendToTrackingPlayersFiltered(Packet<? super ClientGamePacketListener> packet, Predicate<ServerPlayer> filter) { sent.add(packet); }
        };
        ServerEntity[] tracker = new ServerEntity[1];
        h.startSequence().thenIdle(2).thenExecute(() -> {
            h.assertTrue(cart.getBehavior() instanceof NewMinecartBehavior, "named cart uses new physics");
            cart.setDeltaMovement(new Vec3(0.3, 0, 0));
            tracker[0] = new ServerEntity(h.getLevel(), cart, UpdateInterval.periodic(1), true, capture);
        }).thenExecuteFor(6, () -> tracker[0].sendChanges()).thenExecute(() -> {
            List<Packet<?>> flat = new ArrayList<>();
            for (Packet<?> p : sent) {
                if (p instanceof ClientboundBundlePacket bundle) bundle.subPackets().forEach(flat::add);
                else flat.add(p);
            }
            h.assertFalse(flat.stream().anyMatch(p -> p instanceof ClientboundMoveMinecartPacket),
                    "vanilla clients ignore experimental minecart packets");
            h.assertTrue(flat.stream().anyMatch(p -> p instanceof ClientboundMoveEntityPacket || p instanceof ClientboundEntityPositionSyncPacket),
                    "cart must sync with regular movement packets, got " + flat);
        }).thenSucceed();
    }

    private AbstractMinecart track(GameTestHelper h) {
        for (int x = 0; x < 8; x++) {
            h.setBlock(new BlockPos(x, 0, 1), Blocks.STONE);
            h.setBlock(new BlockPos(x, 1, 1), Blocks.RAIL.defaultBlockState().setValue(RailBlock.SHAPE, RailShape.EAST_WEST));
        }
        return h.spawn(EntityTypes.MINECART, new BlockPos(1, 1, 1));
    }
}
