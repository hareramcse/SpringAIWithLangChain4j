package com.hs.travel_agent.config;

import java.sql.Connection;
import java.util.Locale;

import javax.sql.DataSource;

public final class DataSourceSupport {

	private DataSourceSupport() {
	}

	public static boolean isPostgreSql(DataSource dataSource) {
		try (Connection connection = dataSource.getConnection()) {
			String url = connection.getMetaData().getURL();
			if (url != null && url.toLowerCase(Locale.ROOT).startsWith("jdbc:postgresql:")) {
				return true;
			}
			String product = connection.getMetaData().getDatabaseProductName();
			return product != null && product.toLowerCase(Locale.ROOT).contains("postgresql");
		} catch (Exception ex) {
			return false;
		}
	}
}