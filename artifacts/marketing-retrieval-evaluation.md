# Marketing Retrieval Evaluation

- Embedding: `bge-m3`
- Model: `BAAI/bge-m3`
- Runtime: Python 3.13.7, PyTorch 2.15.0+cu132, FAISS 1.16.1
- Hardware: NVIDIA GeForce RTX 4060 8 GB
- Corpus: 11 reviewed sources, 357 cited chunks
- Evaluation date: 2026-12-10
- Hit@5: **8/8 (100.0%)**

## Baseline comparison

The same eight exact queries were also run against the dependency-free hash
index. Hash reached **4/8 Hit@5 (50.0%)**; BGE-M3 reached **8/8 Hit@5
(100.0%)**. The hash adapter missed three Vietnamese semantic queries and the
English double-points query. This is an eight-case smoke test, not a claim of
production search accuracy. Similarity scores from different embedding methods
are not directly comparable.

## VI_NEAR_EXPIRY_MARKDOWN

- Language: `vi`
- Query: Cửa hàng nên giảm giá thực phẩm còn hai ngày sử dụng như thế nào để vừa giảm lãng phí vừa bảo vệ lợi nhuận?
- Expected sources: `EDEKA_WASTELESS_CASE, RESEARCH_PRICING_SALIENCE_WASTE, REFED_RETAILER_SOLUTIONS, REFED_RETAIL_ACTION_GUIDE, CARREFOUR_FOOD_WASTE_ACTIONS`
- Result: HIT
- First relevant rank: 1

### rank 1 · score 0.6560

- Source: `REFED_RETAILER_SOLUTIONS`
- Chunk: `CHK_4a8b98cee75f8a2d0851d901`
- Citation: [Solutions for Food Waste in Grocery Stores for Retailers](https://refed.org/stakeholders/retailers/)
- Heading: How Can Retailers Reduce Food Waste?

> How Can Retailers Reduce Food Waste? Stakeholder Recommendations

### rank 2 · score 0.6257

- Source: `CARREFOUR_FOOD_WASTE_ACTIONS`
- Chunk: `CHK_ca28e19eb173b3e4fffc7dfc`
- Citation: [Tackling Food Waste - Carrefour 2022](https://www.carrefour.com/sites/default/files/2023-06/Tackling%20food%20waste%20Carrefour%202022.pdf)
- Heading: 3 2. The Group’s action plans

> 3 2. The Group’s action plans 2.1 Reducing the quantity of markdown in stores In a drive to reduce in-store markdown – the quantity Promote damaged products of products that are withdrawn from sale – solutions are implemented to improve inventory and order In 2021, Carrefour France installed “zero waste chal- management, promote short expiry dates and sell lenge” furniture units in 30 of its stores: they are used products beyond their minimum best-before date, as to display unbroken eggs from damaged or soiled well as promoting damaged products. boxes, sold loose at low prices. In order not to

### rank 3 · score 0.5927

- Source: `EU_CAP_NEAR_EXPIRY_CAMPAIGN`
- Chunk: `CHK_9af709fa7e2f0b0150360be2`
- Citation: [Encouraging Shoppers to Choose Near-Expiry Dairy Products](https://eu-cap-network.ec.europa.eu/projects/practice-abstracts/encouraging-shoppers-choose-near-expiry-dairy-products-danish-awareness_en)
- Heading: Encouraging Shoppers to Choose Near-Expiry Dairy Products: A Danish Awareness Campaign

> Encouraging Shoppers to Choose Near-Expiry Dairy Products: A Danish Awareness Campaign This intervention focuses on reducing food waste by using in-store communication and social media awareness campaign to create awareness of short-shelf-life dairy products. The activity focused on two main drivers of waste: over-production caused by retail forecasting requirements, and consumers avoiding products close to their use-by date despite them being safe and high quality. Through content shared on Facebook and Instagram and signs set-up in two different stores, the campaign encouraged shoppers to ac

### rank 4 · score 0.5822

- Source: `EBRD_RETAILER_ROADMAP`
- Chunk: `CHK_3732f87f7095975ef3e21984`
- Citation: [Key Action and Investment Areas for Retailers](https://www.ebrd.com/content/dam/ebrd_dxp/assets/pdfs/legal-reform/energy-and-climate-change/Roadmap%20for%20retailers%20-%20Final.pdf)
- Heading: September 2021 7 Key action and investment areas for retailers

> September 2021 7 Key action and investment areas for retailers This can be in categories, such as fresh fruit and before’ or ‘use by’ dates by 20% or more is & targets achieved with limited capital investment through vegetables and bakery). This is in line ➔ Optimise supply chain for waste reduction. a common tactic used by leading retailers. partnering with local or national ‘food surplus with published studies. 3. There is research that quantifies which practices Ensuring these processes are in place and Data & management’ platforms. This is a relatively new are most likely to deliver reduct

### rank 5 · score 0.5793

- Source: `CARREFOUR_FOOD_WASTE_ACTIONS`
- Chunk: `CHK_093d1bb2001098c09e6f9209`
- Citation: [Tackling Food Waste - Carrefour 2022](https://www.carrefour.com/sites/default/files/2023-06/Tackling%20food%20waste%20Carrefour%202022.pdf)
- Heading: 3 2. The Group’s action plans

> 3 2. The Group’s action plans To go further in reducing food waste, the Carrefour Stores are responsible for finding solutions suited to Group is getting its suppliers collectively involved in their environments for selling products rather than finding innovative solutions: marking them down. Examples of solutions include cutting pineapples whose leaves are dry, misting leafy In 2017, the Group and its suppliers initiated a joint vegetables, selling croissants with almonds or bread- programme to extend or do away with use-by dates. crumbs from dry bread. So far, more than 400 Carrefour own-bra

## VI_DAIRY_AWARENESS

- Language: `vi`
- Query: Có case thực tế nào khuyến khích khách mua sản phẩm sữa gần hết hạn không?
- Expected sources: `EU_CAP_NEAR_EXPIRY_CAMPAIGN`
- Result: HIT
- First relevant rank: 1

### rank 1 · score 0.6078

- Source: `EU_CAP_NEAR_EXPIRY_CAMPAIGN`
- Chunk: `CHK_9af709fa7e2f0b0150360be2`
- Citation: [Encouraging Shoppers to Choose Near-Expiry Dairy Products](https://eu-cap-network.ec.europa.eu/projects/practice-abstracts/encouraging-shoppers-choose-near-expiry-dairy-products-danish-awareness_en)
- Heading: Encouraging Shoppers to Choose Near-Expiry Dairy Products: A Danish Awareness Campaign

> Encouraging Shoppers to Choose Near-Expiry Dairy Products: A Danish Awareness Campaign This intervention focuses on reducing food waste by using in-store communication and social media awareness campaign to create awareness of short-shelf-life dairy products. The activity focused on two main drivers of waste: over-production caused by retail forecasting requirements, and consumers avoiding products close to their use-by date despite them being safe and high quality. Through content shared on Facebook and Instagram and signs set-up in two different stores, the campaign encouraged shoppers to ac

### rank 2 · score 0.5857

- Source: `CARREFOUR_FOOD_WASTE_ACTIONS`
- Chunk: `CHK_e6104f867428ef4a153b6961`
- Citation: [Tackling Food Waste - Carrefour 2022](https://www.carrefour.com/sites/default/files/2023-06/Tackling%20food%20waste%20Carrefour%202022.pdf)
- Heading: Proof of purchase Collection Collect at specified time time chosen

> Proof of purchase Collection Collect at specified time time chosen 7 Examples of best-before dates being extended on Carrefour products: brioche toast, best-before date extended from 6 to 9 months; frozen tuna steak, best-before date extended from 24 to 30 months; multifruit drink, best-before date ex- tended from 6 to 8 months; Carrefour natural yogurt, use-by date extended from 33 to 40 days; chocolate mousse, use-by date extended from 32 to 35 days; raw smoked ham, use-by date extended from 25 to 33 days; veal blanquette, use-by date extended from 35 to 50 days.

### rank 3 · score 0.5607

- Source: `CARREFOUR_FOOD_WASTE_ACTIONS`
- Chunk: `CHK_18ec8ce6158b3fdaf9160cf2`
- Citation: [Tackling Food Waste - Carrefour 2022](https://www.carrefour.com/sites/default/files/2023-06/Tackling%20food%20waste%20Carrefour%202022.pdf)
- Heading: Proof of purchase Collection Collect at specified time time chosen

> Proof of purchase Collection Collect at specified time time chosen 5 NOUS ANTI GASPI: In France, Carrefour was keen to Sandrine Saveurs: Since 2020, Sandrine Saveurs has change the way the retail sector operates, by exclu- been working with 30 hypermarkets in the Paris re- sively selling 30 “NOUS anti-gaspi” brand products in gion to create a range of eco-responsible jams. Un- its Paris-region supermarkets. On sale at up to 20% sold fruit is used to make jams, which are then sold cheaper, the NOUS anti-gaspi range features numer- at the store. ous everyday fresh products, including a number of

### rank 4 · score 0.5458

- Source: `EU_CAP_NEAR_EXPIRY_CAMPAIGN`
- Chunk: `CHK_61fc5f5001b244da18bb6f73`
- Citation: [Encouraging Shoppers to Choose Near-Expiry Dairy Products](https://eu-cap-network.ec.europa.eu/projects/practice-abstracts/encouraging-shoppers-choose-near-expiry-dairy-products-danish-awareness_en)
- Heading: Additional information

> Additional information A social media awareness campaign was developed to address two key causes of waste: retail over-forecasting and consumer avoidance of near-expiry products. Simple, non-technical messages reassured consumers about product safety, highlighted food waste impacts, and shared easy ideas for using dairy at home. The campaign was delivered through Facebook and Instagram using reels, posts and influencer content. Performance was assessed using platform analytics such as reach and views. In the two shops, signs were posted near the short-life products, one playing on emotional va

### rank 5 · score 0.5352

- Source: `CARREFOUR_FOOD_WASTE_ACTIONS`
- Chunk: `CHK_093d1bb2001098c09e6f9209`
- Citation: [Tackling Food Waste - Carrefour 2022](https://www.carrefour.com/sites/default/files/2023-06/Tackling%20food%20waste%20Carrefour%202022.pdf)
- Heading: 3 2. The Group’s action plans

> 3 2. The Group’s action plans To go further in reducing food waste, the Carrefour Stores are responsible for finding solutions suited to Group is getting its suppliers collectively involved in their environments for selling products rather than finding innovative solutions: marking them down. Examples of solutions include cutting pineapples whose leaves are dry, misting leafy In 2017, the Group and its suppliers initiated a joint vegetables, selling croissants with almonds or bread- programme to extend or do away with use-by dates. crumbs from dry bread. So far, more than 400 Carrefour own-bra

## VI_LOYALTY_PROMOTION

- Language: `vi`
- Query: Cửa hàng tiện lợi có thể dùng thành viên, tích tem hoặc nhân đôi điểm để chạy khuyến mãi như thế nào?
- Expected sources: `CIRCLEK_CK_CLUB, GS25_MEMBERSHIP, GS25_DOUBLE_POINTS_CASE`
- Result: HIT
- First relevant rank: 1

### rank 1 · score 0.6497

- Source: `CIRCLEK_CK_CLUB`
- Chunk: `CHK_412314d5da29245528313559`
- Citation: [CK Club Loyalty Program](https://www.circlek.com.vn/vi/ck-club/)
- Heading: ƯU ĐÃI CHO THÀNH VIÊN

> ƯU ĐÃI CHO THÀNH VIÊN Tích tem đổi quà

### rank 2 · score 0.6406

- Source: `GS25_DOUBLE_POINTS_CASE`
- Chunk: `CHK_d7d9fbb393c44ed3808b7e3a`
- Citation: [Nhân Đôi Điểm Thành Viên](https://gs25.com.vn/vi/tin-tuc/the-le-chuong-trinh-nhan-doi-diem-thanh-vien-doi-voi-cac-san-pham-tham-gia-chuong-trinh-tu-nha-tai-tro)
- Heading: Overview

> Overview 1. Tên chương trình khuyến mại: NHÂN ĐÔI ĐIỂM THÀNH VIÊN ĐỐI VỚI CÁC SẢN PHẨM THAM GIA CHƯƠNG TRÌNH TỪ NHÀ TÀI TRỢ 2. Địa bàn (phạm vi) khuyến mại: Tất cả các cửa hàng tiện lợi GS 25 và CAFE25 của Công ty TNHH GS 25 Vietnam và của các đối tác nhận nhượng quyền của Công ty TNHH GS 25 Vietnam trên địa bàn Hồ Chí Minh (gồm Hồ Chí Minh trước đây, Bình Dương trước đây, Bà Rịa-Vũng Tàu trước đây), Hà Nội, Cần Thơ, Đồng Tháp (gồm: Tiền Giang trước đây, Đồng Tháp trước đây), Đồng Nai (sau đây gọi tắt là ‘‘hệ thống cửa hàng tiện lợi GS 25 Việt Nam’’). 3. Hình thức khuyến mại: Tổ chức chương tr

### rank 3 · score 0.6242

- Source: `GS25_DOUBLE_POINTS_CASE`
- Chunk: `CHK_568f624cfb96418779f5d364`
- Citation: [Nhân Đôi Điểm Thành Viên](https://gs25.com.vn/vi/tin-tuc/the-le-chuong-trinh-nhan-doi-diem-thanh-vien-doi-voi-cac-san-pham-tham-gia-chuong-trinh-tu-nha-tai-tro)
- Heading: Overview

> Overview Trong thời gian khuyến mại tại Mục 4 của Thông báo này, mỗi 1.000 VND (một nghìn đồng Việt Nam) mua các sản phẩm thuôc nhóm hàng của nhà tài trợ theo danh mục đính kèm tại các cửa hàng tiện lợi GS 25 nêu tại Mục 2 sẽ được quy đổi thành 02 điểm tích lũy vào điểm thưởng thành viên trên Ứng Dụng GS 25 VN.

### rank 4 · score 0.6136

- Source: `GS25_DOUBLE_POINTS_CASE`
- Chunk: `CHK_caf598b7e18bef2e8bcb4171`
- Citation: [Nhân Đôi Điểm Thành Viên](https://gs25.com.vn/vi/tin-tuc/the-le-chuong-trinh-nhan-doi-diem-thanh-vien-doi-voi-cac-san-pham-tham-gia-chuong-trinh-tu-nha-tai-tro)
- Heading: Overview

> Overview Khách hàng có thể sử dụng số điện thoại đã đăng ký chương trình Khách Hàng Thành Viên GS 25 VN khi mua hàng và thanh toán tại hệ thống cửa hàng tiện lợi GS 25 để thực hiện việc tích điểm. Không áp dụng tích điểm đối với trường hợp khách hàng sử dụng voucher do Công ty TNHH GS 25 Vietnam phát hành cho các đối tác để mua sắm hàng hóa/dịch vụ tại hệ thống cửa hàng tiện lợi GS 25. Không áp dụng tích điểm đối với các hóa đơn mua hàng được hưởng chiết khấu theo thỏa thuận mua hàng với Công ty TNHH GS 25 Vietnam hoặc theo các chính sách chiết khấu của Công ty TNHH GS 25 Vietnam tại từng thời

### rank 5 · score 0.6119

- Source: `GS25_DOUBLE_POINTS_CASE`
- Chunk: `CHK_472bda68a9f2ffd4a0cd80d4`
- Citation: [Nhân Đôi Điểm Thành Viên](https://gs25.com.vn/vi/tin-tuc/the-le-chuong-trinh-nhan-doi-diem-thanh-vien-doi-voi-cac-san-pham-tham-gia-chuong-trinh-tu-nha-tai-tro)
- Heading: Overview

> Overview Sử dụng điểm tích lũy: Điểm tích lũy sẽ được dùng để thanh toán cho các lần mua hàng tiếp theo căn cứ theo từng chương trình ưu đãi tại hệ thống cửa hàng tiện lợi GS 25, và điểm tích lũy không được hoàn lại bằng tiền cho khách hàng (chỉ được dùng để thanh toán, quy đổi sản phẩm).

## VI_RETAIL_FOOD_WASTE_GUIDE

- Language: `vi`
- Query: Hướng dẫn vận hành nào giúp nhà bán lẻ giảm thực phẩm bị lãng phí tại cửa hàng?
- Expected sources: `REFED_RETAILER_SOLUTIONS, REFED_RETAIL_ACTION_GUIDE, EBRD_RETAILER_ROADMAP, CARREFOUR_FOOD_WASTE_ACTIONS`
- Result: HIT
- First relevant rank: 1

### rank 1 · score 0.7089

- Source: `REFED_RETAILER_SOLUTIONS`
- Chunk: `CHK_4a8b98cee75f8a2d0851d901`
- Citation: [Solutions for Food Waste in Grocery Stores for Retailers](https://refed.org/stakeholders/retailers/)
- Heading: How Can Retailers Reduce Food Waste?

> How Can Retailers Reduce Food Waste? Stakeholder Recommendations

### rank 2 · score 0.6413

- Source: `REFED_RETAIL_ACTION_GUIDE`
- Chunk: `CHK_25612a07b6d5ffdcb172a4f5`
- Citation: [Retail Food Waste Action Guide](https://assets.refed.org/files/downloads/retail-guide-web.pdf)
- Heading: USING REVERSE LOGISTICS TO PROVIDE ENERGY TO A RETAIL CHAIN

> USING REVERSE LOGISTICS TO PROVIDE ENERGY TO A RETAIL CHAIN ReFED | Retail Food Waste Action Guide 28 THE PATH AHEAD This Guide presents practical solutions for retailers to take action on reducing food waste. Activity on the three fronts of prevention, recovery, and recycling can be achieved by developing a top-down food waste reduction culture that flows from the executive suite to store employees and permeates every department in support of a defined strategy and goals. By delving into new prevention solutions enabled by emerging digital technologies, taking advantage of the PATH Act to imp

### rank 3 · score 0.6201

- Source: `REFED_RETAIL_ACTION_GUIDE`
- Chunk: `CHK_68133f6d26b16b4a4e4551f8`
- Citation: [Retail Food Waste Action Guide](https://assets.refed.org/files/downloads/retail-guide-web.pdf)
- Heading: THE CROWN FAMILY

> THE CROWN FAMILY ABOUT THE RETAIL FOOD WASTE ACTION GUIDE This Guide is designed to help retail businesses understand the size of the food waste prize and provide industry-specific guidance on implementing food waste reduction solutions and recommendations. It is designed for sustainability directors and business function leaders in the U.S. retail industry responsible for creating and implementing food waste reduction strategies. The Guide aims to: • Provide an overview of the national food waste challenge and the retail industry’s opportunity to address it while improving business outcomes. 

### rank 4 · score 0.6099

- Source: `CARREFOUR_FOOD_WASTE_ACTIONS`
- Chunk: `CHK_ca28e19eb173b3e4fffc7dfc`
- Citation: [Tackling Food Waste - Carrefour 2022](https://www.carrefour.com/sites/default/files/2023-06/Tackling%20food%20waste%20Carrefour%202022.pdf)
- Heading: 3 2. The Group’s action plans

> 3 2. The Group’s action plans 2.1 Reducing the quantity of markdown in stores In a drive to reduce in-store markdown – the quantity Promote damaged products of products that are withdrawn from sale – solutions are implemented to improve inventory and order In 2021, Carrefour France installed “zero waste chal- management, promote short expiry dates and sell lenge” furniture units in 30 of its stores: they are used products beyond their minimum best-before date, as to display unbroken eggs from damaged or soiled well as promoting damaged products. boxes, sold loose at low prices. In order not to

### rank 5 · score 0.5962

- Source: `REFED_RETAIL_ACTION_GUIDE`
- Chunk: `CHK_3626e361d337fa31353b02b3`
- Citation: [Retail Food Waste Action Guide](https://assets.refed.org/files/downloads/retail-guide-web.pdf)
- Heading: 6. DIRECT-TO-CUSTOMER DELIVERY

> 6. DIRECT-TO-CUSTOMER DELIVERY ReFED | Retail Food Waste Action Guide 16 RECOVERY SOLUTIONS THE CURRENT LANDSCAPE Recovery is more advanced than prevention among retailers, but there is still considerable opportunity for growth. According to the latest Food Waste Reduction KEY INSIGHTS Alliance survey, 18% of unsaleable food by weight is donated.28 Retailers can improve the participation rate of stores and distribution centers, and even more so the performance Although food recovery of these facilities in recovery of unsaleable food, i.e., the donations capture rate. initiatives already exist 

## EN_DYNAMIC_PRICING

- Language: `en`
- Query: How can dynamic pricing for about-to-expire groceries reduce waste without destroying retail margins?
- Expected sources: `EDEKA_WASTELESS_CASE, RESEARCH_PRICING_SALIENCE_WASTE, REFED_RETAILER_SOLUTIONS, CARREFOUR_FOOD_WASTE_ACTIONS`
- Result: HIT
- First relevant rank: 1

### rank 1 · score 0.6808

- Source: `EDEKA_WASTELESS_CASE`
- Chunk: `CHK_93c5507fa2bb5ca94079044d`
- Citation: [Wasteless Adopted by Edeka for Reducing Food Waste and Boosting Margins](https://impulse-foundation.com/solutions/solutions-explorer/portfolio/use-cases/wasteless-adopted-by-edeka-in-hamburg-for-reducing-food-waste-and-boosting-margins)
- Heading: Wasteless

> Wasteless A dynamic pricing engine to reduce food waste in retail

### rank 2 · score 0.6162

- Source: `CARREFOUR_FOOD_WASTE_ACTIONS`
- Chunk: `CHK_ca28e19eb173b3e4fffc7dfc`
- Citation: [Tackling Food Waste - Carrefour 2022](https://www.carrefour.com/sites/default/files/2023-06/Tackling%20food%20waste%20Carrefour%202022.pdf)
- Heading: 3 2. The Group’s action plans

> 3 2. The Group’s action plans 2.1 Reducing the quantity of markdown in stores In a drive to reduce in-store markdown – the quantity Promote damaged products of products that are withdrawn from sale – solutions are implemented to improve inventory and order In 2021, Carrefour France installed “zero waste chal- management, promote short expiry dates and sell lenge” furniture units in 30 of its stores: they are used products beyond their minimum best-before date, as to display unbroken eggs from damaged or soiled well as promoting damaged products. boxes, sold loose at low prices. In order not to

### rank 3 · score 0.6132

- Source: `REFED_RETAILER_SOLUTIONS`
- Chunk: `CHK_4a8b98cee75f8a2d0851d901`
- Citation: [Solutions for Food Waste in Grocery Stores for Retailers](https://refed.org/stakeholders/retailers/)
- Heading: How Can Retailers Reduce Food Waste?

> How Can Retailers Reduce Food Waste? Stakeholder Recommendations

### rank 4 · score 0.6090

- Source: `EU_CAP_NEAR_EXPIRY_CAMPAIGN`
- Chunk: `CHK_9af709fa7e2f0b0150360be2`
- Citation: [Encouraging Shoppers to Choose Near-Expiry Dairy Products](https://eu-cap-network.ec.europa.eu/projects/practice-abstracts/encouraging-shoppers-choose-near-expiry-dairy-products-danish-awareness_en)
- Heading: Encouraging Shoppers to Choose Near-Expiry Dairy Products: A Danish Awareness Campaign

> Encouraging Shoppers to Choose Near-Expiry Dairy Products: A Danish Awareness Campaign This intervention focuses on reducing food waste by using in-store communication and social media awareness campaign to create awareness of short-shelf-life dairy products. The activity focused on two main drivers of waste: over-production caused by retail forecasting requirements, and consumers avoiding products close to their use-by date despite them being safe and high quality. Through content shared on Facebook and Instagram and signs set-up in two different stores, the campaign encouraged shoppers to ac

### rank 5 · score 0.6071

- Source: `EBRD_RETAILER_ROADMAP`
- Chunk: `CHK_3732f87f7095975ef3e21984`
- Citation: [Key Action and Investment Areas for Retailers](https://www.ebrd.com/content/dam/ebrd_dxp/assets/pdfs/legal-reform/energy-and-climate-change/Roadmap%20for%20retailers%20-%20Final.pdf)
- Heading: September 2021 7 Key action and investment areas for retailers

> September 2021 7 Key action and investment areas for retailers This can be in categories, such as fresh fruit and before’ or ‘use by’ dates by 20% or more is & targets achieved with limited capital investment through vegetables and bakery). This is in line ➔ Optimise supply chain for waste reduction. a common tactic used by leading retailers. partnering with local or national ‘food surplus with published studies. 3. There is research that quantifies which practices Ensuring these processes are in place and Data & management’ platforms. This is a relatively new are most likely to deliver reduct

## EN_DAIRY_CAMPAIGN

- Language: `en`
- Query: What real campaign encouraged shoppers to choose near-expiry dairy products?
- Expected sources: `EU_CAP_NEAR_EXPIRY_CAMPAIGN`
- Result: HIT
- First relevant rank: 1

### rank 1 · score 0.6660

- Source: `EU_CAP_NEAR_EXPIRY_CAMPAIGN`
- Chunk: `CHK_9af709fa7e2f0b0150360be2`
- Citation: [Encouraging Shoppers to Choose Near-Expiry Dairy Products](https://eu-cap-network.ec.europa.eu/projects/practice-abstracts/encouraging-shoppers-choose-near-expiry-dairy-products-danish-awareness_en)
- Heading: Encouraging Shoppers to Choose Near-Expiry Dairy Products: A Danish Awareness Campaign

> Encouraging Shoppers to Choose Near-Expiry Dairy Products: A Danish Awareness Campaign This intervention focuses on reducing food waste by using in-store communication and social media awareness campaign to create awareness of short-shelf-life dairy products. The activity focused on two main drivers of waste: over-production caused by retail forecasting requirements, and consumers avoiding products close to their use-by date despite them being safe and high quality. Through content shared on Facebook and Instagram and signs set-up in two different stores, the campaign encouraged shoppers to ac

### rank 2 · score 0.5754

- Source: `EU_CAP_NEAR_EXPIRY_CAMPAIGN`
- Chunk: `CHK_61fc5f5001b244da18bb6f73`
- Citation: [Encouraging Shoppers to Choose Near-Expiry Dairy Products](https://eu-cap-network.ec.europa.eu/projects/practice-abstracts/encouraging-shoppers-choose-near-expiry-dairy-products-danish-awareness_en)
- Heading: Additional information

> Additional information A social media awareness campaign was developed to address two key causes of waste: retail over-forecasting and consumer avoidance of near-expiry products. Simple, non-technical messages reassured consumers about product safety, highlighted food waste impacts, and shared easy ideas for using dairy at home. The campaign was delivered through Facebook and Instagram using reels, posts and influencer content. Performance was assessed using platform analytics such as reach and views. In the two shops, signs were posted near the short-life products, one playing on emotional va

### rank 3 · score 0.5147

- Source: `CARREFOUR_FOOD_WASTE_ACTIONS`
- Chunk: `CHK_18ec8ce6158b3fdaf9160cf2`
- Citation: [Tackling Food Waste - Carrefour 2022](https://www.carrefour.com/sites/default/files/2023-06/Tackling%20food%20waste%20Carrefour%202022.pdf)
- Heading: Proof of purchase Collection Collect at specified time time chosen

> Proof of purchase Collection Collect at specified time time chosen 5 NOUS ANTI GASPI: In France, Carrefour was keen to Sandrine Saveurs: Since 2020, Sandrine Saveurs has change the way the retail sector operates, by exclu- been working with 30 hypermarkets in the Paris re- sively selling 30 “NOUS anti-gaspi” brand products in gion to create a range of eco-responsible jams. Un- its Paris-region supermarkets. On sale at up to 20% sold fruit is used to make jams, which are then sold cheaper, the NOUS anti-gaspi range features numer- at the store. ous everyday fresh products, including a number of

### rank 4 · score 0.4935

- Source: `CARREFOUR_FOOD_WASTE_ACTIONS`
- Chunk: `CHK_093d1bb2001098c09e6f9209`
- Citation: [Tackling Food Waste - Carrefour 2022](https://www.carrefour.com/sites/default/files/2023-06/Tackling%20food%20waste%20Carrefour%202022.pdf)
- Heading: 3 2. The Group’s action plans

> 3 2. The Group’s action plans To go further in reducing food waste, the Carrefour Stores are responsible for finding solutions suited to Group is getting its suppliers collectively involved in their environments for selling products rather than finding innovative solutions: marking them down. Examples of solutions include cutting pineapples whose leaves are dry, misting leafy In 2017, the Group and its suppliers initiated a joint vegetables, selling croissants with almonds or bread- programme to extend or do away with use-by dates. crumbs from dry bread. So far, more than 400 Carrefour own-bra

### rank 5 · score 0.4915

- Source: `CARREFOUR_FOOD_WASTE_ACTIONS`
- Chunk: `CHK_ca28e19eb173b3e4fffc7dfc`
- Citation: [Tackling Food Waste - Carrefour 2022](https://www.carrefour.com/sites/default/files/2023-06/Tackling%20food%20waste%20Carrefour%202022.pdf)
- Heading: 3 2. The Group’s action plans

> 3 2. The Group’s action plans 2.1 Reducing the quantity of markdown in stores In a drive to reduce in-store markdown – the quantity Promote damaged products of products that are withdrawn from sale – solutions are implemented to improve inventory and order In 2021, Carrefour France installed “zero waste chal- management, promote short expiry dates and sell lenge” furniture units in 30 of its stores: they are used products beyond their minimum best-before date, as to display unbroken eggs from damaged or soiled well as promoting damaged products. boxes, sold loose at low prices. In order not to

## EN_RETAIL_ACTION_GUIDE

- Language: `en`
- Query: What actions should grocery retailers take to prevent and track food waste?
- Expected sources: `REFED_RETAILER_SOLUTIONS, REFED_RETAIL_ACTION_GUIDE, EBRD_RETAILER_ROADMAP`
- Result: HIT
- First relevant rank: 1

### rank 1 · score 0.7647

- Source: `REFED_RETAILER_SOLUTIONS`
- Chunk: `CHK_4a8b98cee75f8a2d0851d901`
- Citation: [Solutions for Food Waste in Grocery Stores for Retailers](https://refed.org/stakeholders/retailers/)
- Heading: How Can Retailers Reduce Food Waste?

> How Can Retailers Reduce Food Waste? Stakeholder Recommendations

### rank 2 · score 0.6770

- Source: `REFED_RETAIL_ACTION_GUIDE`
- Chunk: `CHK_25612a07b6d5ffdcb172a4f5`
- Citation: [Retail Food Waste Action Guide](https://assets.refed.org/files/downloads/retail-guide-web.pdf)
- Heading: USING REVERSE LOGISTICS TO PROVIDE ENERGY TO A RETAIL CHAIN

> USING REVERSE LOGISTICS TO PROVIDE ENERGY TO A RETAIL CHAIN ReFED | Retail Food Waste Action Guide 28 THE PATH AHEAD This Guide presents practical solutions for retailers to take action on reducing food waste. Activity on the three fronts of prevention, recovery, and recycling can be achieved by developing a top-down food waste reduction culture that flows from the executive suite to store employees and permeates every department in support of a defined strategy and goals. By delving into new prevention solutions enabled by emerging digital technologies, taking advantage of the PATH Act to imp

### rank 3 · score 0.6568

- Source: `EBRD_RETAILER_ROADMAP`
- Chunk: `CHK_172afcaa2e75920df46dfda3`
- Citation: [Key Action and Investment Areas for Retailers](https://www.ebrd.com/content/dam/ebrd_dxp/assets/pdfs/legal-reform/energy-and-climate-change/Roadmap%20for%20retailers%20-%20Final.pdf)
- Heading: customer education Retail sustainability & ESG

> customer education Retail sustainability & ESG Retail value chain food waste Finally, retailers should use their position ➔ Participate in local sector initiatives to drive of influence to advocate and educate. up standards and encourage better practice. Key actions & opportunities Significant FLW reduction will require Where these do not exist, consider promoting the development of new public-private platforms cross-sector action and changes to (for instance a voluntary agreement that targets 1. behaviours by consumers. Governance FLW). More information on the benefits of & strategy voluntary

### rank 4 · score 0.6537

- Source: `REFED_RETAILER_SOLUTIONS`
- Chunk: `CHK_9020fd727544a07544c3ae2d`
- Citation: [Solutions for Food Waste in Grocery Stores for Retailers](https://refed.org/stakeholders/retailers/)
- Heading: Retailers

> Retailers Retailers play an integral role in connecting all points in the supply chain, sourcing directly from farms and manufacturers and bringing consumers into their stores to purchase products. As such, they can reduce grocery waste by influencing their suppliers, driving efficiency in their own operations, and engaging with consumers to use and value food more fully.

### rank 5 · score 0.6521

- Source: `EBRD_RETAILER_ROADMAP`
- Chunk: `CHK_6e0c4756b36b6e432861a531`
- Citation: [Key Action and Investment Areas for Retailers](https://www.ebrd.com/content/dam/ebrd_dxp/assets/pdfs/legal-reform/energy-and-climate-change/Roadmap%20for%20retailers%20-%20Final.pdf)
- Heading: Food waste is a “nexus issue” for businesses -

> Food waste is a “nexus issue” for businesses - Retail value Despite the clear economic and environmental chain food waste benefits of tackling food waste, according to the UN, this potential has been woefully under- Key actions & exploited. Given its importance, food waste opportunities should be a core strand of retail sustainability and ESG activities. Action on food waste will 2 5 Alongside appropriate governance, Effective processes for key retail activities 1. help businesses meet the requirements of an Governance increasing number of policy and regulatory retailers should set targets tha

## EN_LOYALTY_POINTS

- Language: `en`
- Query: Show a convenience-store campaign that rewards members with double loyalty points on sponsored products.
- Expected sources: `GS25_DOUBLE_POINTS_CASE, GS25_MEMBERSHIP`
- Result: HIT
- First relevant rank: 1

### rank 1 · score 0.6063

- Source: `GS25_DOUBLE_POINTS_CASE`
- Chunk: `CHK_568f624cfb96418779f5d364`
- Citation: [Nhân Đôi Điểm Thành Viên](https://gs25.com.vn/vi/tin-tuc/the-le-chuong-trinh-nhan-doi-diem-thanh-vien-doi-voi-cac-san-pham-tham-gia-chuong-trinh-tu-nha-tai-tro)
- Heading: Overview

> Overview Trong thời gian khuyến mại tại Mục 4 của Thông báo này, mỗi 1.000 VND (một nghìn đồng Việt Nam) mua các sản phẩm thuôc nhóm hàng của nhà tài trợ theo danh mục đính kèm tại các cửa hàng tiện lợi GS 25 nêu tại Mục 2 sẽ được quy đổi thành 02 điểm tích lũy vào điểm thưởng thành viên trên Ứng Dụng GS 25 VN.

### rank 2 · score 0.6028

- Source: `CIRCLEK_CK_CLUB`
- Chunk: `CHK_412314d5da29245528313559`
- Citation: [CK Club Loyalty Program](https://www.circlek.com.vn/vi/ck-club/)
- Heading: ƯU ĐÃI CHO THÀNH VIÊN

> ƯU ĐÃI CHO THÀNH VIÊN Tích tem đổi quà

### rank 3 · score 0.5658

- Source: `REFED_RETAIL_ACTION_GUIDE`
- Chunk: `CHK_4040bed73c19a6d0d5c56ccb`
- Citation: [Retail Food Waste Action Guide](https://assets.refed.org/files/downloads/retail-guide-web.pdf)
- Heading: 2. MEAL KITS

> 2. MEAL KITS BENEFITS INCLUDE • Increased revenue by providing a service of added convenience for customers.

### rank 4 · score 0.5637

- Source: `GS25_DOUBLE_POINTS_CASE`
- Chunk: `CHK_df75d60dfc5c2ca08358dc24`
- Citation: [Nhân Đôi Điểm Thành Viên](https://gs25.com.vn/vi/tin-tuc/the-le-chuong-trinh-nhan-doi-diem-thanh-vien-doi-voi-cac-san-pham-tham-gia-chuong-trinh-tu-nha-tai-tro)
- Heading: Overview

> Overview Ngay sau khi đăng ký thành công và nhận mã số thành viên GS 25 VN, khách hàng có thể tham gia mua các sản phẩm thuộc nhóm hàng của nhà Tài trợ để tích lũy điểm ngay.

### rank 5 · score 0.5606

- Source: `GS25_MEMBERSHIP`
- Chunk: `CHK_64eb9ac66cbc90ff8dc17e4f`
- Citation: [GS25 Vietnam Membership Program](https://gs25.com.vn/vi/membership)
- Heading: Chương trình thành viên GS25

> Chương trình thành viên GS25 Khám phá hệ thống tích điểm và quyền lợi dành riêng cho thành viên GS25. Mua sắm càng nhiều - nhận ưu đãi càng hấp dẫn.
