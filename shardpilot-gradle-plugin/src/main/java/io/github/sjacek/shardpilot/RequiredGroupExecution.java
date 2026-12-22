package io.github.sjacek.shardpilot;

import org.gradle.api.GradleException;
import org.gradle.api.tasks.testing.TestDescriptor;
import org.gradle.api.tasks.testing.TestListener;
import org.gradle.api.tasks.testing.TestResult;

import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

/** Verifies actual native class execution, including a missing or overridden ordering adapter. */
final class RequiredGroupExecution implements TestListener {
    private final List<List<String>> groups = new ArrayList<>();
    private final List<StartedClass> started = new ArrayList<>();

    private record StartedClass(String name, String worker) { }

    RequiredGroupExecution(Properties properties) {
        int count = Integer.parseInt(properties.getProperty("groups"));
        for (int group = 1; group <= count; group++) {
            var members = List.of(properties.getProperty("group." + group + ".members").split(","));
            if (members.size() > 1) groups.add(members);
        }
    }

    boolean isEmpty() { return groups.isEmpty(); }

    // A native class suite sits under the Gradle worker suite. Parameterized and nested
    // descriptors sit below the class and do not participate in the ordering contract.
    @Override public void beforeSuite(TestDescriptor suite) {
        TestDescriptor parent = suite.getParent();
        if (suite.getClassName() != null && parent != null && parent.getClassName() == null && parent.getParent() != null) {
            started.add(new StartedClass(suite.getClassName(), parent.getName()));
        }
    }

    @Override public void afterSuite(TestDescriptor suite, TestResult result) {
        if (suite.getParent() != null || result.getResultType() == TestResult.ResultType.FAILURE) return;
        var names = started.stream().map(StartedClass::name).toList();
        for (List<String> group : groups) {
            int first = names.indexOf(group.get(0));
            if (first < 0 || first + group.size() > started.size()
                    || !names.subList(first, first + group.size()).equals(group)
                    || started.subList(first, first + group.size()).stream().map(StartedClass::worker).distinct().count() != 1) {
                throw new GradleException("Required ShardPilot group did not execute consecutively in one worker: " + group);
            }
        }
    }

    @Override public void beforeTest(TestDescriptor test) { }
    @Override public void afterTest(TestDescriptor test, TestResult result) { }
}
