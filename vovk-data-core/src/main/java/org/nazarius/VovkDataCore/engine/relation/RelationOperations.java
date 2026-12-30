package org.nazarius.VovkDataCore.engine.relation;

import java.util.Collection;
import org.nazarius.VovkDataCore.metadata.TableMetadata;

/** What cascading needs from a particular kind of storage; none of these operations cascade themselves */
public interface RelationOperations extends RelatedRows {
    <T> int insert(TableMetadata<T> metadata, Collection<T> entities);

    <T> int update(TableMetadata<T> metadata, T entity);

    <T> int deleteByIds(TableMetadata<T> metadata, Collection<Object> ids);
}
