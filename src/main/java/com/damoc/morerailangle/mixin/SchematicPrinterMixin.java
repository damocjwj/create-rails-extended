/*
 * Copyright (c) 2026 damocjwj
 * SPDX-License-Identifier: MPL-2.0
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.damoc.morerailangle.mixin;

import com.damoc.morerailangle.schematic.TrackSchematicData;
import com.damoc.morerailangle.track.CarrierTrackNode;
import com.damoc.morerailangle.track.spatial.SpatialCurves;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.simibubi.create.content.schematics.SchematicPrinter;
import com.simibubi.create.content.schematics.requirement.ItemRequirement;
import com.simibubi.create.content.trains.track.TrackBlockEntity;
import java.util.LinkedHashSet;
import net.createmod.catnip.levelWrappers.SchematicLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Preserve the native printer and inventory consumer; adapt only our blueprint entities. */
@Mixin(value = SchematicPrinter.class, remap = false)
abstract class SchematicPrinterMixin {
  @Shadow private SchematicLevel blockReader;
  @Unique private Level morerailangle$destination;
  @Unique private boolean morerailangle$checkingPeer;

  @Inject(method = "shouldPlaceBlock", at = @At("RETURN"), cancellable = true, require = 1)
  private void compatibleTarget(
      Level level,
      SchematicPrinter.PlacementPredicate predicate,
      BlockPos pos,
      CallbackInfoReturnable<Boolean> cir) {
    if (!cir.getReturnValue() || morerailangle$checkingPeer || blockReader == null) return;
    if (!(blockReader.getBlockEntity(pos) instanceof TrackBlockEntity incoming)) return;
    var peers = new LinkedHashSet<BlockPos>();
    if (incoming instanceof CarrierTrackNode node) {
      if (level.getBlockEntity(pos) instanceof CarrierTrackNode existing
          && !TrackSchematicData.compatible(existing, node)) {
        cir.setReturnValue(false);
        return;
      }
      peers.addAll(node.straightLinks().keySet());
    }
    incoming
        .getConnections()
        .forEach(
            (peer, curve) -> {
              if (incoming instanceof CarrierTrackNode
                  || TrackSchematicData.involvesRational(curve)
                  || SpatialCurves.isSpatial(curve)
                  || blockReader.getBlockEntity(peer) instanceof CarrierTrackNode) peers.add(peer);
            });
    if (peers.isEmpty()) return;
    var printer = (SchematicPrinter) (Object) this;
    morerailangle$checkingPeer = true;
    try {
      for (var peer : peers) {
        var planned = blockReader.getBlockEntity(peer);
        var actual = level.getBlockEntity(peer);
        if (actual instanceof CarrierTrackNode r && planned instanceof CarrierTrackNode p) {
          if (!TrackSchematicData.compatible(r, p)) {
            cir.setReturnValue(false);
            return;
          }
          if (r.lanes().keySet().containsAll(p.lanes().keySet())) continue;
        }
        if (actual instanceof TrackBlockEntity r && planned instanceof TrackBlockEntity p) {
          var previous = r.getConnections().get(pos);
          var requested = p.getConnections().get(pos);
          if (previous != null && requested != null && !previous.equalsSansMaterial(requested)) {
            cir.setReturnValue(false);
            return;
          }
          if (!(actual instanceof CarrierTrackNode)
              && !(planned instanceof CarrierTrackNode)
              && level.getBlockState(peer) == blockReader.getBlockState(peer)) {
            continue;
          }
        }
        if (!printer.shouldPlaceBlock(level, predicate, peer)) {
          cir.setReturnValue(false);
          return;
        }
      }
    } finally {
      morerailangle$checkingPeer = false;
    }
  }

  @WrapOperation(
      method = "handleCurrentTarget",
      at =
          @At(
              value = "INVOKE",
              target =
                  "Lcom/simibubi/create/content/schematics/SchematicPrinter$BlockTargetHandler;handle(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/block/entity/BlockEntity;)V"),
      require = 1,
      allow = 1)
  private void shotData(
      SchematicPrinter.BlockTargetHandler handler,
      BlockPos pos,
      BlockState state,
      BlockEntity be,
      Operation<Void> original) {
    if (be instanceof CarrierTrackNode node && morerailangle$destination != null)
      be = TrackSchematicData.printingCopy(node, morerailangle$destination);
    original.call(handler, pos, state, be);
  }

  @Inject(method = "loadSchematic", at = @At("RETURN"), require = 1)
  private void loaded(ItemStack stack, Level level, boolean client, CallbackInfo ci) {
    morerailangle$destination = level;
    if (blockReader != null) TrackSchematicData.sanitize(blockReader);
  }

  @Inject(method = "resetSchematic", at = @At("RETURN"), require = 1)
  private void reset(CallbackInfo ci) {
    morerailangle$destination = null;
  }

  @Inject(method = "getCurrentRequirement", at = @At("HEAD"), cancellable = true, require = 1)
  private void requirement(CallbackInfoReturnable<ItemRequirement> cir) {
    var printer = (SchematicPrinter) (Object) this;
    if (blockReader == null || printer.getPrintStage() == SchematicPrinter.PrintStage.ENTITIES)
      return;
    if (blockReader.getBlockEntity(printer.getCurrentTarget()) instanceof CarrierTrackNode node)
      cir.setReturnValue(TrackSchematicData.requirement(node, morerailangle$destination));
  }

  @WrapOperation(
      method = "markAllBlockRequirements",
      at =
          @At(
              value = "INVOKE",
              target =
                  "Lcom/simibubi/create/content/schematics/requirement/ItemRequirement;of(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/block/entity/BlockEntity;)Lcom/simibubi/create/content/schematics/requirement/ItemRequirement;"),
      require = 1,
      allow = 1)
  private ItemRequirement checklist(
      BlockState state,
      BlockEntity be,
      Operation<ItemRequirement> original,
      @Local(argsOnly = true) Level world) {
    return be instanceof CarrierTrackNode node
        ? TrackSchematicData.requirement(node, world)
        : original.call(state, be);
  }
}
