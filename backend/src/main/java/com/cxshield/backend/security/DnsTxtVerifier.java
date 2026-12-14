package com.cxshield.backend.security;

import java.util.ArrayList;
import java.util.Hashtable;
import java.util.List;

import javax.naming.Context;
import javax.naming.NamingEnumeration;
import javax.naming.NamingException;
import javax.naming.directory.Attribute;
import javax.naming.directory.Attributes;
import javax.naming.directory.DirContext;
import javax.naming.directory.InitialDirContext;

import org.springframework.stereotype.Component;

/**
 * Tra cứu bản ghi DNS TXT để xác minh quyền sở hữu domain doanh nghiệp (E32.2).
 */
@Component
public class DnsTxtVerifier {

	public List<String> lookupTxtRecords(String domain) {
		Hashtable<String, String> env = new Hashtable<>();
		env.put(Context.INITIAL_CONTEXT_FACTORY, "com.sun.jndi.dns.DnsContextFactory");
		env.put("com.sun.jndi.dns.timeout.initial", "2500");
		env.put("com.sun.jndi.dns.timeout.retries", "1");

		DirContext context = null;
		try {
			context = new InitialDirContext(env);
			Attributes attrs = context.getAttributes(domain, new String[] { "TXT" });
			Attribute txtAttr = attrs.get("TXT");
			if (txtAttr == null) {
				return List.of();
			}
			List<String> records = new ArrayList<>();
			NamingEnumeration<?> values = txtAttr.getAll();
			while (values.hasMore()) {
				Object item = values.next();
				if (item != null) {
					records.add(item.toString().replace("\"", "").trim());
				}
			}
			return records;
		}
		catch (NamingException ex) {
			return List.of();
		}
		finally {
			if (context != null) {
				try {
					context.close();
				}
				catch (NamingException ignored) {
				}
			}
		}
	}

}
