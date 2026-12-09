package com.example.freeai;

import org.junit.Test;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import static org.junit.Assert.*;

/** Regression tests for the model-independent orchestration contract. */
public class AgentOrchestratorTest {
    private static final class FakeProvider implements ModelProvider {
        final List<String> prompts = new ArrayList<>();
        boolean failOnSecond;
        @Override public String getId() { return "fake-test"; }
        @Override public String getDisplayName() { return "Fake test provider"; }
        @Override public boolean isReady() { return true; }
        @Override public String generate(String systemPrompt, List<ChatTurn> turns,
                                         CancellationToken cancellation) throws Exception {
            prompts.add(systemPrompt);
            if (failOnSecond && prompts.size() == 2) throw new IllegalStateException("simulated failure");
            assertEquals(1, turns.size());
            assertEquals(ChatTurn.Role.USER, turns.get(0).getRole());
            assertTrue(turns.get(0).getContent().contains("YÊU CẦU GỐC"));
            return "result-" + prompts.size();
        }
    }

    @Test public void runsRolesSequentiallyAndPreservesOutputs() throws Exception {
        FakeProvider provider = new FakeProvider();
        AgentOrchestrator orchestrator = new AgentOrchestrator(provider);
        AgentOrchestrator.RunResult result = orchestrator.run(
            "Build a sample Android screen",
            Arrays.asList(AgentRole.PLANNER, AgentRole.REVIEWER),
            null, null
        );
        assertEquals(2, result.getOutputs().size());
        assertEquals("result-1", result.getOutputs().get(0).getContent());
        assertEquals("result-2", result.getOutputs().get(1).getContent());
        assertTrue(provider.prompts.get(0).contains("PROJECT MANAGER"));
        assertTrue(provider.prompts.get(1).contains("INDEPENDENT CODE REVIEWER"));
    }

    @Test public void stopsPipelineWhenProviderFails() throws Exception {
        FakeProvider provider = new FakeProvider();
        provider.failOnSecond = true;
        try {
            new AgentOrchestrator(provider).run(
                "Test failure handling",
                Arrays.asList(AgentRole.PLANNER, AgentRole.REVIEWER, AgentRole.BUILD_AGENT),
                null, null
            );
            fail("Expected provider failure");
        } catch (IllegalStateException expected) {
            assertEquals("simulated failure", expected.getMessage());
            assertEquals("Pipeline must stop after the failed role", 2, provider.prompts.size());
        }
    }

    @Test public void rejectsEmptyBriefAndUnavailableProvider() throws Exception {
        FakeProvider provider = new FakeProvider();
        AgentOrchestrator orchestrator = new AgentOrchestrator(provider);
        try {
            orchestrator.run("  ", Arrays.asList(AgentRole.PLANNER), null, null);
            fail("Expected empty brief rejection");
        } catch (IllegalArgumentException expected) {
            assertTrue(expected.getMessage().contains("empty"));
        }

        ModelProvider unavailable = new FakeProvider() {
            @Override public boolean isReady() { return false; }
        };
        try {
            new AgentOrchestrator(unavailable).run(
                "Valid brief", Arrays.asList(AgentRole.PLANNER), null, null);
            fail("Expected unavailable provider rejection");
        } catch (IllegalStateException expected) {
            assertTrue(expected.getMessage().contains("not ready"));
        }
    }

    @Test public void honorsCancellationBeforeNextRole() throws Exception {
        FakeProvider provider = new FakeProvider();
        AgentOrchestrator.Cancellation cancelled = new AgentOrchestrator.Cancellation() {
            @Override public boolean isCancellationRequested() { return true; }
        };
        try {
            new AgentOrchestrator(provider).run(
                "Cancellation test",
                Arrays.asList(AgentRole.PLANNER, AgentRole.REVIEWER),
                cancelled, null
            );
            fail("Expected cancellation");
        } catch (InterruptedException expected) {
            assertTrue(provider.prompts.isEmpty());
        }
    }
}
