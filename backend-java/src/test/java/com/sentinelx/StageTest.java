package com.sentinelx;

import static com.sentinelx.incidents.Stage.*;
import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

class StageTest {
 @Test void cannotBypassInvestigationOrReopenClosedIncident(){
   assertFalse(OPEN.permits(CLOSED));
   assertTrue(OPEN.permits(INVESTIGATING));
   assertTrue(INVESTIGATING.permits(RESOLVED));
   assertTrue(RESOLVED.permits(INVESTIGATING));
   assertTrue(RESOLVED.permits(CLOSED));
   assertFalse(CLOSED.permits(INVESTIGATING));
 }
}
