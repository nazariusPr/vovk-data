package org.nazarius.VovkDataInMemory.fixtures;

import org.nazarius.VovkDataCore.annotations.Entity;
import org.nazarius.VovkDataCore.annotations.PrimaryKey;

@Entity(name = "sample_entities")
public class SampleEntity {

    @PrimaryKey
    private Long id;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }
}
