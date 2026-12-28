package ac.voidac.checks.type;

import com.github.retrooper.packetevents.protocol.packettype.PacketType;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
public @interface SendsHandled {
    PacketType.Play.Server[] value();
}
