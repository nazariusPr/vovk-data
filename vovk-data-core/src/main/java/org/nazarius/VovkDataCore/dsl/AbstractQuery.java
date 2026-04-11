package org.nazarius.VovkDataCore.dsl;

import java.util.ArrayList;
import java.util.List;
import org.nazarius.VovkDataCore.utils.Page;
import org.nazarius.VovkDataCore.utils.Pageable;

public abstract class AbstractQuery<T> {

    protected final Class<T> clazz;

    protected Condition rootCondition;
    protected final List<Sort> sorts = new ArrayList<>();
    protected Integer limit;
    protected Integer offset;

    protected AbstractQuery(Class<T> clazz) {
        this.clazz = clazz;
    }

    public AbstractQuery<T> where(Condition condition) {
        this.rootCondition = condition;
        return this;
    }

    public AbstractQuery<T> and(Condition condition) {
        if (rootCondition == null) {
            rootCondition = condition;
        } else {
            rootCondition = CompositeCondition.and(rootCondition, condition);
        }
        return this;
    }

    public AbstractQuery<T> or(Condition condition) {
        if (rootCondition == null) {
            rootCondition = condition;
        } else {
            rootCondition = CompositeCondition.or(rootCondition, condition);
        }
        return this;
    }

    public AbstractQuery<T> sort(Sort sort) {
        this.sorts.add(sort);
        return this;
    }

    public AbstractQuery<T> limit(int limit) {
        this.limit = limit;
        return this;
    }

    public AbstractQuery<T> offset(int offset) {
        this.offset = offset;
        return this;
    }

    public abstract List<T> list();

    public abstract T first();

    public abstract Page<T> page(Pageable pageable);

    public abstract long count();

    public abstract int delete();

    public Condition getCondition() {
        return rootCondition;
    }

    public List<Sort> getSorts() {
        return sorts;
    }

    public Integer getLimit() {
        return limit;
    }

    public Integer getOffset() {
        return offset;
    }

    public Class<T> getClazz() {
        return clazz;
    }
}
