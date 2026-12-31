package com.liquidglasstv.launcher.ui;

import com.liquidglasstv.updatecore.LeafWave;
import org.junit.Test;
import static org.junit.Assert.*;

public class LeafWaveTest {
    private static float[] frame(float phase) {
        float[] vertices = new float[LeafWave.FLOAT_COUNT];
        float offset = (1 - LeafWave.FIT) / 2f;
        LeafWave.fill(vertices,offset,offset,LeafWave.FIT,LeafWave.FIT,phase);
        return vertices;
    }

    private static int at(int col, int row) { return 2 * (row * (LeafWave.COLUMNS + 1) + col); }

    private static float cross(float[] v,int a,int b,int c) {
        return (v[b]-v[a])*(v[c+1]-v[a+1])-(v[b+1]-v[a+1])*(v[c]-v[a]);
    }

    @Test public void continuousLoop() {
        assertArrayEquals(frame(0),frame(1),.000001f);
        assertArrayEquals(frame(.183f),frame(1.183f),.000001f);
    }

    @Test public void waveNeverClipsOrFoldsBitmapMesh() {
        for (int step=0;step<120;step++) {
            float[] v=frame(step/120f);
            for (float coord:v) assertTrue(coord>=0f && coord<=1f);
            for (int y=0;y<LeafWave.ROWS;y++) for (int x=0;x<LeafWave.COLUMNS;x++) {
                int a=at(x,y), b=at(x+1,y), c=at(x,y+1), d=at(x+1,y+1);
                // Both triangles must retain positive orientation throughout the cycle.
                assertTrue(cross(v,a,b,c)>0);
                assertTrue(cross(v,b,d,c)>0);
            }
        }
    }

    @Test public void silhouetteBendsRatherThanMerelyMovingRigidly() {
        float[] a=frame(.25f), b=frame(.75f);
        int start=at(0,LeafWave.ROWS), tip=at(LeafWave.COLUMNS,0);
        int middle=at(LeafWave.COLUMNS/2,LeafWave.ROWS/2);
        // Deviance of the center from the line joining ends swaps sign during the flutter.
        assertTrue(curvature(a,start,tip,middle)>.06f);
        assertTrue(curvature(b,start,tip,middle)<-.06f);
    }

    private static float curvature(float[] v,int a,int b,int m) {
        return (v[m]+v[m+1] - (v[a]+v[a+1]+v[b]+v[b+1])/2f)/2f;
    }
}
