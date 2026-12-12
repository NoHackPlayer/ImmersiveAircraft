package immersive_aircraft.fabric.cobalt.registration;

import immersive_aircraft.cobalt.registration.CobaltFuelRegistry;
import immersive_aircraft.util.Utils;
import net.fabricmc.fabric.api.transfer.v1.context.ContainerItemContext;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidConstants;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidStorage;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.fabricmc.fabric.api.transfer.v1.item.ContainerStorage;
import net.fabricmc.fabric.api.transfer.v1.storage.Storage;
import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CookingFuel;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.providers.number.ints.ResolvableInt;

import java.util.Optional;

public class CobaltFuelRegistryImpl extends CobaltFuelRegistry {
    private static volatile MinecraftServer server;

    public CobaltFuelRegistryImpl() {
        INSTANCE = this;
    }

    public static void setServer(MinecraftServer srv) {
        server = srv;
    }

    @Override
    public int get(ItemStack stack) {
        if (stack.isEmpty()) {
            return 0;
        }
        CookingFuel fuel = stack.get(DataComponents.COOKING_FUEL);
        if (fuel == null) {
            return 0;
        }
        MinecraftServer srv = server;
        if (srv != null) {
            ServerLevel level = srv.overworld();
            if (level != null) {
                LootContext context = new LootContext.Builder(
                        new LootParams.Builder(level).create(LootContextParamSets.EMPTY)
                ).create(Optional.empty());
                return ResolvableInt.getFromItem(stack, DataComponents.COOKING_FUEL, CookingFuel::burnTime, context, 0);
            }
        }
        // Client-side fallback when CookingFuel component is present (e.g. GUI/tooltips on dedicated servers)
        if (fuel.burnTime() instanceof ResolvableInt.Constant constant) {
            return constant.value();
        }
        return 1600;
    }

    @Override
    public int getFluidFuelTime(ItemStack stack) {
        return refuelFluid(stack.copy(), ContainerItemContext.withConstant(stack), true);
    }

    @Override
    public int refuelFluid(Container inventory, int slot) {
        int time = refuelFluid(inventory.getItem(slot), ContainerItemContext.ofSingleSlot(ContainerStorage.of(inventory, null).getSlot(slot)), false);
        if (time > 0) {
            inventory.setChanged();
        }
        return time;
    }

    private int refuelFluid(ItemStack stack, ContainerItemContext context, boolean simulate) {
        Storage<FluidVariant> storage = FluidStorage.ITEM.find(stack, context);
        if (storage == null) {
            return 0;
        }
        for (var view : storage.nonEmptyViews()) {
            FluidVariant fluid = view.getResource();
            int time = Utils.getFluidFuelTime(fluid.getFluid());
            if (time > 0) {
                try (Transaction transaction = Transaction.openNested(Transaction.getCurrentUnsafe())) {
                    if (storage.extract(fluid, FluidConstants.BUCKET, transaction) == FluidConstants.BUCKET) {
                        if (!simulate) {
                            transaction.commit();
                        }
                        return time;
                    }
                }
            }
        }
        return 0;
    }
}
