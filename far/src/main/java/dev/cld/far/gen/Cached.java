package dev.cld.far.gen;

// То, что лежит в кэше рельефа (TileCache): выборка старых режимов или столбцы пост-режимов.
public interface Cached {
    long bytes();
    void write(java.io.DataOutputStream out) throws java.io.IOException;
}
