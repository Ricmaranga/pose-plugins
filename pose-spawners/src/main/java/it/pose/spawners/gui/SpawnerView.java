package it.pose.spawners.gui;

import it.pose.spawners.model.SpawnerData;

/** A menu showing one spawner, so services can refresh or close every viewer of that spawner. */
public interface SpawnerView {

    SpawnerData data();

    void refreshView();

    void closeView();
}
