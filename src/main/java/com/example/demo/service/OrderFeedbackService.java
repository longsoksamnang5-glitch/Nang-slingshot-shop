package com.example.demo.service;

import com.example.demo.Entity.Customer;
import com.example.demo.Entity.Order;
import com.example.demo.Entity.OrderFeedback;
import com.example.demo.Repository.ApplicationUserRepository;
import com.example.demo.Repository.OrderFeedbackRepository;
import com.example.demo.Repository.OrderRepository;
import com.example.demo.dto.FeedbackForm;
import com.example.demo.dto.FeedbackListItem;
import com.example.demo.enums.OrderStatus;
import com.example.demo.exception.BusinessException;
import com.example.demo.exception.ConflictException;
import jakarta.validation.Valid;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OrderFeedbackService {

    private final ApplicationUserRepository userRepository;
    private final OrderRepository orderRepository;
    private final OrderFeedbackRepository feedbackRepository;

    public OrderFeedbackService(ApplicationUserRepository userRepository,
                                OrderRepository orderRepository,
                                OrderFeedbackRepository feedbackRepository) {
        this.userRepository = userRepository;
        this.orderRepository = orderRepository;
        this.feedbackRepository = feedbackRepository;
    }

    @Transactional
    public void submit(String username, String orderNumber, @Valid FeedbackForm form) {
        Customer customer = currentCustomer(username);
        Order order = orderRepository.findByOrderNumberAndCustomerId(orderNumber, customer.getId())
                .orElseThrow(() -> new BusinessException("Order not found"));

        if (order.getStatus() != OrderStatus.DELIVERED) {
            throw new BusinessException("You can rate the delivery only after the order is delivered");
        }
        if (feedbackRepository.existsByOrderId(order.getId())) {
            throw new ConflictException("You have already submitted feedback for this order");
        }
        if (form.getStars() == null || form.getStars() < 1 || form.getStars() > 5) {
            throw new BusinessException("Choose a rating from 1 to 5 stars");
        }

        String comment = form.getComment() == null ? null : form.getComment().trim();
        if (comment != null) {
            if (comment.length() > 500) {
                throw new BusinessException("Comment must be 500 characters or fewer");
            }
            if (comment.isEmpty()) {
                comment = null;
            }
        }

        OrderFeedback feedback = new OrderFeedback();
        feedback.setOrder(order);
        feedback.setCustomer(customer);
        feedback.setStars(form.getStars());
        feedback.setComment(comment);
        try {
            feedbackRepository.saveAndFlush(feedback);
        } catch (DataIntegrityViolationException e) {
            throw new ConflictException("You have already submitted feedback for this order");
        }
    }

    @Transactional(readOnly = true)
    public java.util.Optional<OrderFeedback> findForOrder(Long orderId) {
        return feedbackRepository.findByOrderId(orderId);
    }

    @Transactional(readOnly = true)
    public Page<FeedbackListItem> search(String keyword, Integer stars, int page, int size) {
        String kw = keyword == null ? "" : keyword.trim();
        int starFilter = stars == null ? 0 : stars;
        Pageable pageable = PageRequest.of(Math.max(page, 0), size,
                Sort.by(Sort.Direction.DESC, "createdAt", "id"));
        return feedbackRepository.search(kw, starFilter, pageable)
                .map(f -> new FeedbackListItem(
                        f.getId(), f.getOrder().getId(), f.getOrder().getOrderNumber(),
                        f.getCustomer().getFullName(), f.getStars(), f.getComment(),
                        f.isUnread(), f.getCreatedAt()));
    }

    @Transactional(readOnly = true)
    public java.util.List<FeedbackListItem> latest(int size) {
        return search("", null, 0, size).getContent();
    }

    @Transactional(readOnly = true)
    public long unreadCount() {
        return feedbackRepository.countByUnreadTrue();
    }

    @Transactional(readOnly = true)
    public Double averageRating() {
        Double average = feedbackRepository.averageStars();
        return average == null ? 0.0 : average;
    }

    @Transactional
    public void markRead(Long id) {
        OrderFeedback feedback = feedbackRepository.findById(id)
                .orElseThrow(() -> new BusinessException("Feedback not found"));
        feedback.setUnread(false);
        feedbackRepository.save(feedback);
    }

    private Customer currentCustomer(String username) {
        var user = userRepository.findWithCustomerByUsername(username)
                .orElseThrow(() -> new BusinessException("Account not found"));
        if (user.getCustomer() == null) {
            throw new BusinessException("Your account is not linked to a customer profile");
        }
        return user.getCustomer();
    }
}
