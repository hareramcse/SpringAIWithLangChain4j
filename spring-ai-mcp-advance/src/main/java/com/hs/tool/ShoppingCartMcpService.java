package com.hs.tool;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.hs.dto.SuggestItemsModels.ItemSuggestion;
import com.hs.dto.SuggestItemsModels.SuggestItemsResponse;
import com.hs.entity.CartItem;
import com.hs.repository.CartItemRepository;

@Service
public class ShoppingCartMcpService {

	private static final Logger log = LoggerFactory.getLogger(ShoppingCartMcpService.class);

	private static final Map<String, Double> PRODUCTS = Map.of(
			"iPhone", 79_999.0,
			"MacBook Air", 129_999.0,
			"Boat Airdopes", 1_999.0);

	private final CartItemRepository cartItemRepository;

	public ShoppingCartMcpService(CartItemRepository cartItemRepository) {
		this.cartItemRepository = cartItemRepository;
	}

	@Transactional
	public String addToCart(String productName, int quantity) {
		if (!PRODUCTS.containsKey(productName)) {
			return "Product not found. Available: " + PRODUCTS.keySet();
		}

		double unitPrice = PRODUCTS.get(productName);
		CartItem cartItem = cartItemRepository.findByProductId(productName).orElseGet(CartItem::new);

		if (cartItem.getProductId() == null) {
			cartItem.setProductId(productName);
			cartItem.setProductName(productName);
			cartItem.setQuantity(quantity);
		}
		else {
			cartItem.setQuantity(cartItem.getQuantity() + quantity);
		}

		cartItem.setPrice(cartItem.getQuantity() * unitPrice);
		cartItemRepository.save(cartItem);
		return quantity + " " + productName + " added to cart. Total price: " + cartItem.getPrice();
	}

	@Transactional
	public String removeCart(String productName) {
		cartItemRepository.deleteByProductId(productName);
		return productName + " removed from cart.";
	}

	public List<CartItem> getCarts() {
		return cartItemRepository.findAll();
	}

	public double getCartTotal() {
		return cartItemRepository.findAll().stream()
				.mapToDouble(CartItem::getPrice)
				.sum();
	}

	public String ping() {
		return "pong";
	}

	public SuggestItemsResponse suggestItems(String query, int limit) {
		int safeLimit = Math.clamp(limit, 1, 20);
		String q = query == null ? "" : query.trim();
		String qLower = q.toLowerCase();

		Set<String> inCartIds = cartItemRepository.findAll().stream()
				.map(CartItem::getProductId)
				.collect(Collectors.toSet());

		List<String> names = new ArrayList<>(PRODUCTS.keySet());
		List<String> matched = names.stream()
				.filter(n -> qLower.isEmpty() || n.toLowerCase().contains(qLower))
				.sorted(suggestionComparator(qLower, inCartIds))
				.limit(safeLimit)
				.toList();

		String note = null;
		if (!qLower.isEmpty() && matched.isEmpty()) {
			matched = names.stream()
					.sorted(suggestionComparator("", inCartIds))
					.limit(safeLimit)
					.toList();
			note = "No product name contained that text; showing general suggestions from the catalog.";
		}

		List<ItemSuggestion> suggestions = matched.stream()
				.map(name -> toSuggestion(name, inCartIds, qLower))
				.toList();

		log.debug("suggestItems query='{}' limit={} hits={}", q, safeLimit, suggestions.size());
		return new SuggestItemsResponse(suggestions, q, safeLimit, note);
	}

	private static Comparator<String> suggestionComparator(String qLower, Set<String> inCartIds) {
		return Comparator
				.comparing((String name) -> matchRank(name, qLower))
				.thenComparing(inCartIds::contains)
				.thenComparing(name -> name.toLowerCase());
	}

	private static int matchRank(String name, String qLower) {
		if (qLower.isEmpty()) {
			return 0;
		}
		int idx = name.toLowerCase().indexOf(qLower);
		return idx < 0 ? Integer.MAX_VALUE : idx;
	}

	private ItemSuggestion toSuggestion(String name, Set<String> inCartIds, String qLower) {
		double unitPrice = PRODUCTS.get(name);
		boolean inCart = inCartIds.contains(name);
		String reason;
		if (qLower.isEmpty()) {
			reason = inCart ? "Already in cart; user may want to add more." : "Not in cart yet; good candidate to suggest.";
		}
		else if (name.toLowerCase().contains(qLower)) {
			reason = inCart ? "Matches search and is already in cart." : "Matches search and is not in cart.";
		}
		else {
			reason = "Catalog option (broad suggestion).";
		}
		return new ItemSuggestion(name, unitPrice, inCart, reason);
	}

}