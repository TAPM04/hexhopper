package tapm.hexhopper;

import net.fabricmc.api.ModInitializer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tapm.hexhopper.event.HopperCompassHandler;

public class HexHopper implements ModInitializer {
	public static final String MOD_ID = "hexhopper";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	@Override
	public void onInitialize() {
		HopperCompassHandler.register();
		LOGGER.info("HexHopper initialized — omnidirectional hoppers active");
	}
}