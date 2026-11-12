package it.bamboo.spawners.gui;

import it.bamboo.spawners.model.SpawnerData;

/** A menu showing one spawner, so services can refresh or close every viewer of that spawner. */
public interface SpawnerView {

    SpawnerData data();

    void refreshView();

    void closeView();
}
