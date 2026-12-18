package threatinc;

import java.util.HashSet;
import java.util.Set;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.combat.BaseHullMod;
import com.fs.starfarer.api.combat.ShipAPI;
import com.fs.starfarer.api.combat.ShipHullSpecAPI;
import com.fs.starfarer.api.graphics.SpriteAPI;

/**
 * Hidden hullmod built into the converted hulls and their crewed twins: one look in every view, the
 * Threat-palette recolour under vanilla's fragment panels (the user, 2026-12-10: "our skins, with those
 * cool threat panels overlayed"). Vanilla's FragmentSwarmHullmod skips any hull tagged threat, and the
 * swarm's skins carry that tag for ThreatCombatStrategyAI, so this lays the overlay there.
 *
 * The overlay lives only on a ShipAPI, so the skins name a campaign sprite with the panels baked in
 * (tools/converted-hulls/gen.py bake_panels) for fleet tooltips, the encounter dialog and the fleet
 * screen; here, in combat and refit, the bare recolour goes on the ship before the live overlay is laid,
 * so the panels are not drawn twice.
 */
public class ThreatFragmentOverlay extends BaseHullMod {

	/** The skin's sprite ends in this; its bare twin (gen.py BARE_SUFFIX) ends in {@link #BARE_SUFFIX}. */
	private static final String SPRITE_SUFFIX = "_conv.png";
	private static final String BARE_SUFFIX = "_conv_bare.png";
	/** Bare sprites already handed to loadTexture: no spec names them, so the game does not load them. */
	private static final Set<String> LOADED = new HashSet<String>();

	/** Puts the bare recolour on the ship and lays the overlay FragmentSwarmHullmod lays on untagged hulls. */
	@Override
	public void applyEffectsAfterShipCreation(ShipAPI ship, String id) {
		// without the bare sprite the ship keeps the campaign one, whose panels are baked in already
		if (!setBareSprite(ship)) return;
		ship.setExtraOverlay(Global.getSettings().getSpriteName("misc", "fragment_swarm"));
		ship.setExtraOverlayMatchHullColor(false);
		ship.setExtraOverlayShadowOpacity(1f);
	}

	/** Swaps the skin's panelled campaign sprite for its bare recolour (same size); false when it could not. */
	private static boolean setBareSprite(ShipAPI ship) {
		try {
			ShipHullSpecAPI spec = ship.getHullSpec();
			String campaign = spec == null ? null : spec.getSpriteName();
			if (campaign == null || !campaign.endsWith(SPRITE_SUFFIX)) return false;
			String path = campaign.substring(0, campaign.length() - SPRITE_SUFFIX.length()) + BARE_SUFFIX;
			if (LOADED.add(path)) Global.getSettings().loadTexture(path);
			SpriteAPI sprite = Global.getSettings().getSprite(path);
			if (sprite == null || sprite.getTextureId() == 0) return false;
			// a loaded sprite pivots on its middle; the hull pivots on its .ship "center" (the Onslaught 52 px lower)
			SpriteAPI old = ship.getSpriteAPI();
			if (old != null) sprite.setCenter(old.getCenterX(), old.getCenterY());
			ship.setSprite(sprite);
			return true;
		} catch (Exception e) {
			Global.getLogger(ThreatFragmentOverlay.class).warn("ThreatInc: converted hull keeps its campaign sprite: " + e);
			return false;
		}
	}
}
