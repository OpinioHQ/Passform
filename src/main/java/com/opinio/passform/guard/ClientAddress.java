package com.opinio.passform.guard;

import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.HexFormat;

// 횟수 제한에서 한 IP로 세는 단위. IPv4는 주소 그대로, IPv6는 앞 64비트로 묶는다(한 가입자가 /64를 통째로 받는다).
// 주소는 request.getRemoteAddr()만 쓴다. Caddy 뒤의 실제 IP는 server.forward-headers-strategy=native가 맞춘다.
final class ClientAddress {

	private ClientAddress() {
	}

	static String keyOf(String remoteAddr) {
		if (remoteAddr == null || remoteAddr.indexOf(':') < 0) {
			return String.valueOf(remoteAddr);
		}
		try {
			// 콜론이 있는 문자열은 IPv6 표기로만 해석된다. 이름 조회를 하지 않는다.
			InetAddress address = InetAddress.getByName(remoteAddr);
			if (address instanceof Inet6Address) {
				byte[] bytes = address.getAddress();
				return HexFormat.of().formatHex(bytes, 0, 8) + "::/64";
			}
			// IPv4 대응 IPv6(::ffff:a.b.c.d)는 IPv4 주소로 센다.
			return address.getHostAddress();
		}
		catch (UnknownHostException e) {
			return remoteAddr;
		}
	}

}
