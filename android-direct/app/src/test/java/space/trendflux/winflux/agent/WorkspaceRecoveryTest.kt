package space.trendflux.winflux.agent

import org.junit.Assert.*
import org.junit.Test
import java.io.IOException

class WorkspaceRecoveryTest {
    @Test fun accessFailuresAreRecognized() {
        assertTrue(workspaceAccessRejected(FreshError(401)))
        assertTrue(workspaceAccessRejected(FreshError(403)))
        assertFalse(workspaceAccessRejected(FreshError(429)))
        assertFalse(workspaceAccessRejected(IOException()))
    }
    @Test fun acknowledgedWriteDoesNotEncourageDuplicateSubmit() {
        assertTrue(workspaceRequestMessage(IOException(),true,true).startsWith("Saved successfully"))
    }
    @Test fun ambiguousWriteRequiresReconciliation() {
        assertTrue(workspaceRequestMessage(IOException(),false,true).startsWith("Save outcome not confirmed"))
        assertTrue(workspaceRequestMessage(FreshError(503),false,true).contains("before submitting again"))
    }
    @Test fun conflictAndRateLimitAreActionable() {
        assertTrue(workspaceRequestMessage(FreshError(409,"23505")).contains("already exists"))
        assertTrue(workspaceRequestMessage(FreshError(409,"40001")).contains("changed"))
        assertTrue(workspaceRequestMessage(FreshError(429)).contains("later"))
    }
}
