package foulscar.chunkwhitelist.mixin;

import net.minecraft.core.world.save.ISaveFormat;
import net.minecraft.core.world.save.LevelStorageBase;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(LevelStorageBase.class)
public interface LevelStorageBaseAccessor {
	@Accessor("saveFormat")
	ISaveFormat chunkWhitelist$getSaveFormat();

	@Accessor("worldDirName")
	String chunkWhitelist$getWorldDirName();
}
