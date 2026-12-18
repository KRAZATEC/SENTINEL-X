package com.sentinelx.incidents;

public enum Stage {
 OPEN, INVESTIGATING, RESOLVED, CLOSED;

 public boolean permits(Stage next){
   return switch(this){
     case OPEN -> next==INVESTIGATING;
     case INVESTIGATING -> next==RESOLVED;
     case RESOLVED -> next==CLOSED || next==INVESTIGATING;
     case CLOSED -> false;
   };
 }
}
