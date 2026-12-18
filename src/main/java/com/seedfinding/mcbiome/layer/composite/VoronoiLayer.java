package com.seedfinding.mcbiome.layer.composite;

import com.seedfinding.mcbiome.layer.IntBiomeLayer;
import com.seedfinding.mccore.rand.seed.SeedMixer;
import com.seedfinding.mccore.rand.seed.WorldSeed;
import com.seedfinding.mccore.version.MCVersion;

public class VoronoiLayer extends IntBiomeLayer {

	private final long seed;
	private final boolean is3D;
	private final double[] offsets = new double[8 * 3];
	private int cellX = Integer.MAX_VALUE, cellY, cellZ;

	public VoronoiLayer(MCVersion version, long worldSeed, boolean is3D, IntBiomeLayer parent) {
		super(version, worldSeed, version.isOlderThan(MCVersion.v1_15) ? 10L : 0L, parent);
		this.seed = version.isOlderThan(MCVersion.v1_15) ? worldSeed : WorldSeed.toHash(worldSeed);
		this.is3D = is3D;
	}

	private static double calcContribution(double[] d, int x, int z) {
		return ((double)x - d[1]) * ((double)x - d[1]) + ((double)z - d[0]) * ((double)z - d[0]);
	}

	private static double[] calcOffset(long layerSeed, int x, int z, int offX, int offZ) {
		long mixedSeed = SeedMixer.mixSeed(layerSeed, x + offX);
		mixedSeed = SeedMixer.mixSeed(mixedSeed, z + offZ);
		mixedSeed = SeedMixer.mixSeed(mixedSeed, x + offX);
		mixedSeed = SeedMixer.mixSeed(mixedSeed, z + offZ);
		double d1 = ((double)(int)Math.floorMod(mixedSeed >> 24, 1024L) / 1024.0D - 0.5D) * 3.6D + offX;
		mixedSeed = SeedMixer.mixSeed(mixedSeed, layerSeed);
		double d2 = ((double)(int)Math.floorMod(mixedSeed >> 24, 1024L) / 1024.0D - 0.5D) * 3.6D + offZ;
		return new double[] {d1, d2};
	}

	private void setOffset(int index, int x, int y, int z) {
		long mixedSeed = SeedMixer.mixSeed(seed, x);
		mixedSeed = SeedMixer.mixSeed(mixedSeed, y);
		mixedSeed = SeedMixer.mixSeed(mixedSeed, z);
		mixedSeed = SeedMixer.mixSeed(mixedSeed, x);
		mixedSeed = SeedMixer.mixSeed(mixedSeed, y);
		mixedSeed = SeedMixer.mixSeed(mixedSeed, z);
		this.offsets[index] = distribute(mixedSeed);
		mixedSeed = SeedMixer.mixSeed(mixedSeed, seed);
		this.offsets[index + 1] = distribute(mixedSeed);
		mixedSeed = SeedMixer.mixSeed(mixedSeed, seed);
		this.offsets[index + 2] = distribute(mixedSeed);
	}

	private static double distribute(long seed) {
		double d = ((seed >> 24) & 1023L) / 1024.0D;
		return (d - 0.5D) * 0.9D;
	}

	private static double square(double d) {
		return d * d;
	}

	public long getSeed() {
		return this.seed;
	}

	public boolean is3D() {
		return this.is3D;
	}

	@Override
	public int sample(int x, int y, int z) {
		return this.getVersion().isOlderThan(MCVersion.v1_15) ? this.sample14minus(x, z) : this.sample15plus(x, y, z);
	}

	private int sample14minus(int x, int z) {
		int offset;
		x -= 2;
		z -= 2;
		int pX = x >> 2;
		int pZ = z >> 2;
		int sX = pX << 2;
		int sZ = pZ << 2;
		double[] off_0_0 = calcOffset(this.layerSeed, sX, sZ, 0, 0);
		double[] off_1_0 = calcOffset(this.layerSeed, sX, sZ, 4, 0);
		double[] off_0_1 = calcOffset(this.layerSeed, sX, sZ, 0, 4);
		double[] off_1_1 = calcOffset(this.layerSeed, sX, sZ, 4, 4);

		int cell = (z & 3) * 4 + (x & 3);
		double corner0 = calcContribution(off_0_0, cell >> 2, cell & 3);
		double corner1 = calcContribution(off_1_0, cell >> 2, cell & 3);
		double corner2 = calcContribution(off_0_1, cell >> 2, cell & 3);
		double corner3 = calcContribution(off_1_1, cell >> 2, cell & 3);
		if(corner0 < corner1 && corner0 < corner2 && corner0 < corner3) {
			offset = 0;
		} else if(corner1 < corner0 && corner1 < corner2 && corner1 < corner3) {
			offset = 1;
		} else if(corner2 < corner0 && corner2 < corner1 && corner2 < corner3) {
			offset = 2;
		} else {
			offset = 3;
		}

		//  X -> (offset&1)
		// _________
		// | 0 | 1 |   Z (offset>>1)
		// |---|---|   |
		// | 2 | 3 |  \_/
		// |___|___|

		return this.getParent(IntBiomeLayer.class).get(pX + (offset & 1), 0, pZ + (offset >> 1));
	}

	private int sample15plus(int x, int y, int z) {
		x -= 2;
		y -= 2;
		z -= 2;
		int baseX = x >> 2;
		int baseY = y >> 2;
		int baseZ = z >> 2;

		// All blocks in a 4x4x4 cell share the same eight corner offsets.
		if (baseX != cellX || baseY != cellY || baseZ != cellZ) {
			for (int corner = 0; corner < 8; corner++) {
				this.setOffset(3 * corner, baseX + (corner >> 2), baseY + ((corner >> 1) & 1), baseZ + (corner & 1));
			}
			cellX = baseX;
			cellY = baseY;
			cellZ = baseZ;
		}

		double fx = (x & 3) / 4.0D;
		double fy = (y & 3) / 4.0D;
		double fz = (z & 3) / 4.0D;
		int index = 0;
		double min = Double.POSITIVE_INFINITY;

		for (int corner = 0; corner < 8; ++corner) {
			int offset = 3 * corner;
			double dx = fx - (corner >> 2) + offsets[offset];
			double dy = fy - ((corner >> 1) & 1) + offsets[offset + 1];
			double dz = fz - (corner & 1) + offsets[offset + 2];
			double distance = square(dz) + square(dy) + square(dx);
			if (distance < min) {
				index = corner;
				min = distance;
			}
		}

		int xFinal = baseX + (index >> 2);
		int yFinal = baseY + ((index >> 1) & 1);
		int zFinal = baseZ + (index & 1);
		return this.getParent(IntBiomeLayer.class).get(xFinal, this.is3D ? yFinal : 0, zFinal);
	}

}
