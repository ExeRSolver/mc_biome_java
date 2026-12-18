package com.seedfinding.mcbiome;

import com.seedfinding.mcbiome.biome.Biome;
import com.seedfinding.mcbiome.biome.Biomes;
import com.seedfinding.mcbiome.layer.BiomeLayer;
import com.seedfinding.mcbiome.source.EndBiomeSource;
import com.seedfinding.mcbiome.source.NetherBiomeSource;
import com.seedfinding.mcbiome.source.OverworldBiomeSource;
import com.seedfinding.mccore.util.pos.BPos;
import com.seedfinding.mccore.version.MCVersion;
import com.seedfinding.mcseed.rand.JRand;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

public class TestBiomeSampling {
	private static final MCVersion VERSION = MCVersion.v1_16_1;

	@Test
	public void layerChoicesMatchFloorMod() {
		BiomeLayer layer = new OverworldBiomeSource(VERSION, -42L).full;
		layer.setSeed(-113, 21);
		for (int i = 0; i < 256; i++) {
			for (int bound = 2; bound <= 5; bound++) {
				assertEquals(Math.floorMod(layer.localSeed >> 24, (long)bound), layer.nextInt(bound));
			}
		}
	}

	@Test
	public void rectangularSampleMatchesIndividualLookups() {
		OverworldBiomeSource source = new OverworldBiomeSource(VERSION, 84L);
		int[] ids = source.full.sample(-17, 0, -12, 47, 1, 33);
		OverworldBiomeSource reference = new OverworldBiomeSource(VERSION, 84L);
		for (int z = 0; z < 33; z++) {
			for (int x = 0; x < 47; x++) {
				assertEquals(reference.getBiomeForNoiseGen(x - 17, 0, z - 12).getId(), ids[x * 33 + z]);
			}
		}
	}

	@Test
	public void netherHeightAndUniqueBiomeOrder() {
		NetherBiomeSource source = new NetherBiomeSource(VERSION, 42L);
		for (int y = -32; y <= 32; y++) {
			assertSame(source.getBiomeForNoiseGen(-4, 0, 6), source.getBiomeForNoiseGen(-4, y, 6));
		}

		source.addDimension();
		Set<Biome> expected = new LinkedHashSet<>();
		for (int z = -12; z <= 12; z++) {
			for (int x = -12; x <= 12; x++) {
				for (int y = -12; y <= 12; y++) {
					int id = source.full.sample(x, y, z);
					assertEquals(id, source.getBiomeForNoiseGen(x, y, z).getId());
					expected.add(Biomes.REGISTRY.get(id));
				}
			}
		}
		List<Biome> actual = new ArrayList<>();
		assertTrue(source.iterateUniqueBiomes(0, 0, 0, 48, actual::add));
		assertEquals(new ArrayList<>(expected), actual);
	}

	@Test
	public void nearestSearchVisitsBothSidesOfEachRingInOrder() {
		OverworldBiomeSource source = new OverworldBiomeSource(VERSION, 0L) {
			@Override
			public Biome getBiomeForNoiseGen(int x, int y, int z) {
				return x == 4 && z == -2 || x == -4 && z == 0 ? Biomes.FOREST : Biomes.PLAINS;
			}
		};
		BPos result = source.locateBiome(0, 0, 0, 16, 2, Collections.singleton(Biomes.FOREST), new JRand(1L), true);
		assertEquals(new BPos(16, 0, -8), result);
	}

	@Test
	public void endHeightPreservesVersionSpecificOverflow() {
		EndBiomeSource modern = new EndBiomeSource(VERSION, 42L);
		EndBiomeSource legacy = new EndBiomeSource(MCVersion.v1_13_2, 42L);
		assertTrue(Float.isNaN(modern.height.getNoiseValueAt(50000, 0)));
		assertFalse(Float.isNaN(legacy.height.getNoiseValueAt(50000, 0)));
	}
}
