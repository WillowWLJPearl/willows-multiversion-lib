package dev.willow.multiversionlib.resourcepack;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.logging.Logger;

/** Forge 1.7/1.8 exposes gui publicly; later Forge uses getGui(). */
final class LegacyGuiEventAccess {
    private static final Logger LOG=Logger.getLogger("willowsmultiversionlib");
    private LegacyGuiEventAccess(){}
    static Object screen(Object event,Class<?> eventType){
        try{
            try{
                Method getter=eventType.getMethod("getGui");
                return getter.invoke(event);
            }catch(NoSuchMethodException oldForge){
                Field field=eventType.getField("gui");
                return field.get(event);
            }
        }catch(ReflectiveOperationException|RuntimeException failure){
            LOG.warning("[WML] Cannot read Forge GUI event: "+failure);
            return null;
        }
    }
}
