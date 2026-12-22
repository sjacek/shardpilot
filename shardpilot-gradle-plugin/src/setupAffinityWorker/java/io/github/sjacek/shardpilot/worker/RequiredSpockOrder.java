package io.github.sjacek.shardpilot.worker;

import org.jspecify.annotations.NullMarked;
import org.junit.platform.engine.FilterResult;
import org.junit.platform.engine.TestDescriptor;
import org.junit.platform.engine.support.descriptor.ClassSource;
import org.junit.platform.launcher.PostDiscoveryFilter;
import org.spockframework.runtime.SpockNode;

import java.io.IOException;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Properties;

/** Reorders native Spock descriptors without wrapping their test identities or results. */
public final class RequiredSpockOrder implements PostDiscoveryFilter {
    @Override
    @NullMarked
    public FilterResult apply(TestDescriptor descriptor) {
        if (System.getProperty("shardpilot.setupAffinityOrder") != null
                && descriptor.isRoot() && descriptor.getUniqueId().getEngineId().orElse("").equals("spock")) {
            descriptor.orderChildren(RequiredSpockOrder::ordered);
        }
        return FilterResult.included("ShardPilot preserves native test eligibility");
    }

    private static List<TestDescriptor> ordered(List<TestDescriptor> children) {
        var properties = new Properties();
        try {
            properties.load(new StringReader(System.getProperty("shardpilot.setupAffinityOrder")));
        } catch (IOException failure) {
            throw new IllegalStateException("Cannot read ShardPilot worker order", failure);
        }
        var byName = new LinkedHashMap<String, TestDescriptor>();
        for (TestDescriptor child : children) {
            if (child.getSource().orElse(null) instanceof ClassSource source
                    && byName.put(source.getClassName(), child) != null) {
                throw new IllegalStateException("Duplicate Spock class descriptor");
            }
        }
        var result = new ArrayList<TestDescriptor>(children.size());
        var grouped = new ArrayList<TestDescriptor>();
        int groups = Integer.parseInt(properties.getProperty("groups"));
        for (int group = 1; group <= groups; group++) {
            var members = List.of(properties.getProperty("group." + group + ".members").split(","));
            if (members.size() < 2) continue;
            for (String name : members) {
                TestDescriptor child = byName.get(name);
                if (!(child instanceof SpockNode<?> node)) {
                    throw new IllegalStateException("Required ShardPilot group differs from native Spock discovery: " + name);
                }
                if (node.getConfiguration().parallel.enabled || node.getConfiguration().optimizeRunOrder) {
                    throw new IllegalStateException("Required ShardPilot groups need sequential Spock without run-order optimization");
                }
                grouped.add(child);
            }
        }
        for (TestDescriptor child : children) {
            if (!grouped.contains(child)) result.add(child);
        }
        result.addAll(grouped);
        return result;
    }
}
