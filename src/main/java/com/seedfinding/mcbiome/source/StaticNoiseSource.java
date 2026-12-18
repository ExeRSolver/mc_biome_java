package com.seedfinding.mcbiome.source;

import com.seedfinding.mcbiome.biome.surface.builder.BadlandsSurfaceBuilder;
import com.seedfinding.mcbiome.biome.surface.builder.BasaltDeltasSurfaceBuilder;
import com.seedfinding.mcbiome.biome.surface.builder.SoulSandValleySurfaceBuilder;
import com.seedfinding.mcbiome.layer.cache.FloatLayerCache;
import com.seedfinding.mccore.block.Block;
import com.seedfinding.mccore.util.data.Pair;
import com.seedfinding.mccore.util.data.Quad;
import com.seedfinding.mccore.util.data.Triplet;
import com.seedfinding.mcnoise.perlin.OctavePerlinNoiseSampler;
import com.seedfinding.mcnoise.simplex.OctaveSimplexNoiseSampler;
import com.seedfinding.mcseed.rand.JRand;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

/**
 * This class is specific to what we call block noises, they are only called per block and should be aggressively cached, we made sure to not spread them around to
 * ensure peak performance, at no point a noise should be recreated if unnecessary
 */
@SuppressWarnings("unused")
public class StaticNoiseSource {
	// use mainly for snow and lava stuff
	public static final OctaveSimplexNoiseSampler TEMPERATURE_NOISE = new OctaveSimplexNoiseSampler(new JRand(1234L), IntStream.of(0));
	// used for frozen ocean
	public static final OctaveSimplexNoiseSampler FROZEN_TEMPERATURE_NOISE = new OctaveSimplexNoiseSampler(new JRand(3456L), IntStream.of(-2, -1, 0));
	// used for flowers
	public static final OctaveSimplexNoiseSampler BIOME_INFO_NOISE = new OctaveSimplexNoiseSampler(new JRand(2345L), IntStream.of(0));

	public static final FloatLayerCache TEMPERATURE_CACHE = new FloatLayerCache(1024);

	// Nearby seeds share samplers. Bound each cache even when seeds arrive out of order.
	private static final Map<Long, OctavePerlinNoiseSampler> CACHED_VALLEY_NOISE = noiseCache(Runtime.getRuntime().availableProcessors() * 8);
	private static final Map<Long, OctavePerlinNoiseSampler> CACHED_PATCH_NOISE = noiseCache(Runtime.getRuntime().availableProcessors() * 4);

	private static Map<Long, OctavePerlinNoiseSampler> noiseCache(int capacity) {
		return Collections.synchronizedMap(new LinkedHashMap<Long, OctavePerlinNoiseSampler>(capacity, 0.75F, true) {
			@Override
			protected boolean removeEldestEntry(Map.Entry<Long, OctavePerlinNoiseSampler> eldest) {
				return size() > capacity;
			}
		});
	}

	private final long worldSeed;
	private Quad<Block[], OctaveSimplexNoiseSampler, OctaveSimplexNoiseSampler, OctaveSimplexNoiseSampler> badlandsSurface = null;
	private Pair<OctaveSimplexNoiseSampler, OctaveSimplexNoiseSampler> noises = null;
	private OctavePerlinNoiseSampler netherForestsNoise = null;
	private OctavePerlinNoiseSampler netherNoise = null;
	private List<OctavePerlinNoiseSampler> valleyNoise = null;
	private List<OctavePerlinNoiseSampler> patchNoise = null;

	public StaticNoiseSource(long worldSeed) {
		this.worldSeed = worldSeed;
	}

	public long getWorldSeed() {
		return this.worldSeed;
	}

	public Pair<OctaveSimplexNoiseSampler, OctaveSimplexNoiseSampler> getNoises() {
		if(this.noises == null) {
			JRand rand = new JRand(this.getWorldSeed());
			OctaveSimplexNoiseSampler noise = new OctaveSimplexNoiseSampler(rand, IntStream.rangeClosed(-3, 0));
			OctaveSimplexNoiseSampler roofNoise = new OctaveSimplexNoiseSampler(rand, Collections.singletonList(0));
			this.noises = new Pair<>(noise, roofNoise);
		}
		return this.noises;
	}

	public List<OctavePerlinNoiseSampler> getValleyNoise() {
		// max is 5 but since we want adaptive we don't assume that
		if(this.valleyNoise == null) {
			int maxBlocksFloor = Math.max(BasaltDeltasSurfaceBuilder.FLOOR_BLOCK_STATES.size(), SoulSandValleySurfaceBuilder.FLOOR_BLOCK_STATES.size());
			int maxBlocksCeiling = Math.max(BasaltDeltasSurfaceBuilder.CEILING_BLOCK_STATES.size(), SoulSandValleySurfaceBuilder.CEILING_BLOCK_STATES.size());
			this.valleyNoise = new ArrayList<>();
			// floor and ceiling noise
			for(int i = 0; i < maxBlocksFloor + maxBlocksCeiling; i++) {
				OctavePerlinNoiseSampler sampler = CACHED_VALLEY_NOISE.computeIfAbsent(this.getWorldSeed() + i, key -> new OctavePerlinNoiseSampler(new JRand(key), Collections.singletonList(-4)));
				valleyNoise.add(sampler);
			}
		}
		return this.valleyNoise;
	}

	public List<OctavePerlinNoiseSampler> getPatchNoise() {
		if(this.patchNoise == null) {
			int souldSandSize = SoulSandValleySurfaceBuilder.FLOOR_BLOCK_STATES.size() + SoulSandValleySurfaceBuilder.CEILING_BLOCK_STATES.size();
			int basaltSize = BasaltDeltasSurfaceBuilder.FLOOR_BLOCK_STATES.size() + BasaltDeltasSurfaceBuilder.CEILING_BLOCK_STATES.size();
			this.patchNoise = new ArrayList<>();
			this.patchNoise.add(CACHED_PATCH_NOISE.computeIfAbsent(this.getWorldSeed() + souldSandSize, key -> new OctavePerlinNoiseSampler(new JRand(key), Collections.singletonList(0))));
			this.patchNoise.add(CACHED_PATCH_NOISE.computeIfAbsent(this.getWorldSeed() + basaltSize, key -> new OctavePerlinNoiseSampler(new JRand(key), Collections.singletonList(0))));
		}
		return this.patchNoise;
	}

	/**
	 * Compute or get the noises and bands for the Badlands Surface Generator
	 *
	 * @return quad as block[64], pillar noise, pillar roof noise, claybandsOffsetNoise
	 */
	public Quad<Block[], OctaveSimplexNoiseSampler, OctaveSimplexNoiseSampler, OctaveSimplexNoiseSampler> getBadlandsSurface() {
		if(this.badlandsSurface == null) {
			Pair<Block[], OctaveSimplexNoiseSampler> bands = BadlandsSurfaceBuilder.generateBands(this.getWorldSeed());
			Pair<OctaveSimplexNoiseSampler, OctaveSimplexNoiseSampler> noises = getNoises();
			// we store a reference to the noises here but we don't duplicate them.
			this.badlandsSurface = new Quad<>(bands.getFirst(), noises.getFirst(), noises.getSecond(), bands.getSecond());
		}
		return this.badlandsSurface;
	}

	/**
	 * Compute or get the noises for the Frozen Ocean Surface Generator
	 *
	 * @return pair as iceberg, iceberg roof noises
	 */
	public Pair<OctaveSimplexNoiseSampler, OctaveSimplexNoiseSampler> getFrozenOceanSurface() {
		return this.getNoises();
	}

	/**
	 * Compute or get the noise for Nether Forests Surface Generator
	 *
	 * @return decoration noise
	 */
	public OctavePerlinNoiseSampler getNetherForestsNoise() {
		if(this.netherForestsNoise == null) {
			JRand rand = new JRand(this.getWorldSeed());
			this.netherForestsNoise = new OctavePerlinNoiseSampler(rand, Collections.singletonList(0));
		}
		return this.netherForestsNoise;
	}

	/**
	 * Compute or get the noise for Nether Surface Generator
	 *
	 * @return decoration noise
	 */
	public OctavePerlinNoiseSampler getNetherNoise() {
		if(this.netherNoise == null) {
			JRand rand = new JRand(this.getWorldSeed());
			this.netherNoise = new OctavePerlinNoiseSampler(rand, IntStream.rangeClosed(-3, 0));
		}
		return this.netherNoise;
	}

	/**
	 * Compute or get the noise for Basalt Deltas Surface Generator
	 *
	 * @return floor noise, ceiling noise and patch noise
	 */
	public Triplet<List<OctavePerlinNoiseSampler>,List<OctavePerlinNoiseSampler>, OctavePerlinNoiseSampler> getBasaltDeltasNoise() {
		List<OctavePerlinNoiseSampler> valleyNoise = getValleyNoise();
		List<OctavePerlinNoiseSampler> patchNoise = getPatchNoise();
		return new Triplet<>(Arrays.asList(valleyNoise.get(0), valleyNoise.get(1)), Collections.singletonList(valleyNoise.get(2)), patchNoise.get(1));
	}

	/**
	 * Compute or get the noise for Soul Sand Valley Surface Generator
	 *
	 * @return floor noise, ceiling noise and patch noise
	 */
	public Triplet<List<OctavePerlinNoiseSampler>,List<OctavePerlinNoiseSampler>, OctavePerlinNoiseSampler> getSoulSandValleyNoise() {
		List<OctavePerlinNoiseSampler> valleyNoise = getValleyNoise();
		List<OctavePerlinNoiseSampler> patchNoise = getPatchNoise();
		return new Triplet<>(Arrays.asList(valleyNoise.get(0), valleyNoise.get(1)), Arrays.asList(valleyNoise.get(2), valleyNoise.get(3)), patchNoise.get(0));
	}

}
