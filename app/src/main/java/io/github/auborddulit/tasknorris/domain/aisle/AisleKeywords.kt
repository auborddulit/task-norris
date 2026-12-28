/*
 * Liste de mots partie de celles de Shopping List pour Nextcloud
 * (https://github.com/otherworld-dev/Shopping-List), fichiers
 * shopping_list/resources/keywords/fr.json et en.json, version aa3120c.
 * Licence AGPL-3.0-or-later (voir NOTICE.md).
 *
 * Changements pour Task Norris : les mots sont répartis dans des rayons plus
 * fins, des mots manquants sont ajoutés, et quelques mots trop vagues sont
 * retirés (« blanc », par exemple, prenait « vin blanc » pour de la viande).
 */
package io.github.auborddulit.tasknorris.domain.aisle

/** Mots et groupes de mots de chaque rayon, séparés par des virgules. */
internal object AisleKeywords {

    val french: Map<Aisle, String> = mapOf(
        Aisle.PRODUCE to """
            salade, salade verte, laitue, mâche, tomate, pomme de terre, patate, oignon, ail, gingembre,
            carotte, céleri, concombre, poivron, brocoli, épinard, chou frisé, chou, chou-fleur,
            champignon, avocat, maïs, pousses de soja, radis, oignon nouveau, oignons nouveaux, cébette,
            basilic, coriandre, persil, menthe, romarin, thym, aneth, ciboulette, herbes, herbes fraîches,
            laurier, citron, citron vert, orange, clémentine, mandarine, pamplemousse, pomme, banane,
            fruit, fruits rouges, fraise, framboise, myrtille, raisin, melon, pastèque, poire, pêche,
            abricot, mangue, ananas, kiwi, prune, cerise, figue, courgette, aubergine, betterave, navet,
            panais, poireau, asperge, artichaut, fenouil, blette, roquette, cresson, endive, échalote,
            piment, courge, potiron, potimarron, patate douce, nectarine, brugnon, haricots verts,
            petits pois, légume
        """,
        Aisle.BAKERY to """
            pain, petit pain, baguette, ficelle de pain, croissant, pain au chocolat, muffin, bagel,
            tortilla, pain pita, focaccia, ciabatta, pain au levain, brioche, gâteau, pâtisserie, donut,
            beignet, pain de mie, cracotte, tartine, pain à burger, pain burger, pain d'épices, biscotte
        """,
        Aisle.MEAT_FISH to """
            viande, poulet, bœuf, porc, agneau, dinde, canard, veau, gibier, lapin, pintade,
            viande hachée, bœuf haché, steak, steak haché, côte de bœuf, côte, escalope, filet,
            filet mignon, blanc de poulet, blanc de dinde, cuisse, aile, magret, merguez, saumon, thon,
            cabillaud, colin, merlu, lieu, crevette grise, crevette, crabe, homard, moule, palourde,
            huître, anchois, sardine, maquereau, truite, bar, églefin, poisson, calamar, poulpe,
            noix de saint-jacques
        """,
        Aisle.DELI to """
            charcuterie, bacon, jambon, saucisse, lardon, saucisson, chorizo, rillettes,
            pâté de campagne, pâte à tarte, pâte brisée, pâte feuilletée, pâte sablée, pâte à pizza,
            pizza, quiche, houmous, tofu, gnocchi
        """,
        Aisle.DAIRY to """
            lait, fromage, beurre, crème, yaourt, yogourt, œuf, crème fraîche, fromage frais,
            fromage blanc, petit suisse, skyr, mozzarella, cheddar, parmesan, feta, brie, camembert,
            ricotta, gouda, gruyère, comté, emmental, emmental râpé, fromage de chèvre, chèvre,
            reblochon, roquefort, raclette, mascarpone, crème liquide, crème entière, crème légère,
            crème épaisse, margarine, crème dessert, beurre doux, beurre demi-sel, râpé
        """,
        Aisle.HOUSEHOLD to """
            papier toilette, essuie-tout, sopalin, sac poubelle, sacs-poubelle, film alimentaire,
            rouleau d'aluminium, papier aluminium, papier cuisson, film plastique, lessive,
            adoucissant, liquide vaisselle, produit vaisselle, lave-vaisselle, eau de javel,
            vinaigre ménager, éponge, chiffon, pile, ampoule, bougie, allumette,
            désodorisant d'intérieur, désodorisant
        """,
        Aisle.HYGIENE to """
            shampoing, shampooing, après-shampoing, savon, gel douche, dentifrice, brosse à dents,
            déodorant, rasoir, mousse à raser, crème hydratante, crème solaire, lotion, mouchoir,
            mouchoirs en papier, coton, coton-tige, pansement, paracétamol, ibuprofène, vitamine,
            couche, lingette, serviette hygiénique, tampon, lait infantile, petit pot bébé
        """,
        Aisle.PETS to """
            croquette, croquettes pour chien, croquettes pour chat, nourriture pour animaux, pâtée,
            litière, litière pour chat, bac à litière, sacs à déjections, friandises pour chien,
            friandises pour chat, friandises pour animaux, bâtonnets dentaires,
            traitement anti-puces, vermifuge, traitement anti-tiques, shampoing pour animaux,
            panier pour animal, collier, laisse, graines pour oiseaux, nourriture pour poissons, foin,
            nourriture pour lapin, jouet à mâcher, herbe à chat, griffoir
        """,
        Aisle.SAVOURY to """
            riz, riz basmati, riz à risotto, pâtes, nouille, couscous, semoule, quinoa, boulgour,
            spaghetti, penne, fusilli, linguine, tagliatelle, macaroni, lasagne, polenta, chapelure,
            panko, sel, poivre, bouillon, bouillon cube, soupe, conserve, haricot, lentille,
            pois chiche, concentré de tomate, coulis de tomate, tomates concassées, tomates pelées,
            sauce tomate, thon en boîte, sardines à l'huile, lait de coco, huile, huile d'olive,
            huile végétale, huile de tournesol, huile de colza, huile de coco, huile de sésame,
            vinaigre, sauce, sauce soja, sauce poisson, sauce piquante, ketchup, moutarde, mayonnaise,
            olive, câpre, cornichon, chutney, épice, cannelle, cumin, paprika, curcuma, origan, sumac,
            piment de cayenne, muscade, clou de girofle, cardamome, curry, piment en poudre,
            flocons de piment, herbes de provence, chips, popcorn, fruits à coque, cacahuète, amande,
            noix, noix de cajou, noix de coco, crackers, bretzel, gâteaux apéritif
        """,
        Aisle.SWEET to """
            farine, sucre, sucre glace, levure, levure chimique, levure boulangère, levure de bière,
            bicarbonate de soude, fécule de maïs, amidon de maïs, miel, sirop d'érable, confiture,
            compote, pâte à tartiner, beurre de cacahuète, nutella, lait concentré,
            lait concentré sucré, lait concentré non sucré, café, thé, tisane, cacao, vanille,
            flocons d'avoine, céréales, biscuit, cookie, chocolat, bonbon, sucrerie, fruits secs,
            raisins secs, mélange de fruits secs, barre de céréales, poudre d'amande, amandes effilées,
            crème de marron
        """,
        Aisle.DRINKS to """
            boisson, jus, jus de fruits, jus d'orange, jus de pomme, eau, eau gazeuse, eau pétillante,
            soda, coca, limonade, bière, vin, spiritueux, whisky, vodka, gin, rhum, tonic, kombucha,
            smoothie, sirop, boisson concentrée
        """,
        Aisle.FROZEN to """
            glace, glaçon, crème glacée, esquimau, bâtonnets de poisson, frite, sorbet
        """,
    )

    val english: Map<Aisle, String> = mapOf(
        Aisle.PRODUCE to """
            salad, lettuce, tomato, tomatoes, potato, potatoes, onion, garlic, ginger, carrot, celery,
            cucumber, pepper, broccoli, spinach, kale, cabbage, cauliflower, mushroom, avocado, corn,
            bean sprouts, radish, radishes, spring onion, green onion, scallion, herbs, basil, cilantro,
            parsley, mint, rosemary, thyme, dill, chive, lemon, lime, orange, apple, banana, berries,
            strawberry, strawberries, blueberry, blueberries, raspberry, raspberries, grape, melon,
            watermelon, pear, peach, apricot, mango, pineapple, kiwi, plum, cherry, cherries, zucchini,
            courgette, aubergine, eggplant, beetroot, turnip, parsnip, leek, asparagus, artichoke,
            fennel, chard, rocket, arugula, watercress, endive, shallot, chilli, chili, jalapeno,
            habanero, squash, pumpkin, sweet potato, green beans, peas, fruit, vegetables
        """,
        Aisle.BAKERY to """
            bread, roll, baguette, croissant, muffin, bagel, tortilla, pita, naan, focaccia, ciabatta,
            sourdough, brioche, crumpet, scone, cake, pastry, pastries, doughnut
        """,
        Aisle.MEAT_FISH to """
            meat, chicken, beef, pork, lamb, turkey, duck, veal, venison, rabbit, mince, ground beef,
            steak, rib, chop, fillet, chicken breast, breast, thigh, wing, salmon, tuna, cod, prawn,
            shrimp, crab, lobster, mussel, clam, oyster, anchovy, anchovies, sardine, mackerel, trout,
            sea bass, haddock, fish, squid, octopus, scallop
        """,
        Aisle.DELI to """
            bacon, ham, sausage, salami, pepperoni, chorizo, pie crust, puff pastry, shortcrust pastry,
            pizza dough, pizza, quiche, hummus, tofu, gnocchi
        """,
        Aisle.DAIRY to """
            milk, cheese, butter, cream, yoghurt, yogurt, egg, sour cream, cream cheese,
            cottage cheese, mozzarella, cheddar, parmesan, feta, brie, ricotta, gouda, mascarpone,
            whipping cream, double cream, single cream, clotted cream, buttermilk, ghee, margarine,
            custard
        """,
        Aisle.HOUSEHOLD to """
            toilet paper, toilet roll, kitchen roll, paper towel, bin bag, trash bag, cling film, foil,
            aluminium foil, baking paper, plastic wrap, detergent, dish soap, washing up liquid,
            laundry, bleach, sponge, cloth, battery, batteries, light bulb, candle, matches,
            air freshener
        """,
        Aisle.HYGIENE to """
            shampoo, conditioner, soap, body wash, shower gel, toothpaste, toothbrush, deodorant,
            razor, shaving, moisturizer, moisturiser, sunscreen, lotion, tissue, cotton, plaster,
            paracetamol, ibuprofen, vitamin, nappy, nappies, diaper, wipes, baby food
        """,
        Aisle.PETS to """
            dog food, cat food, pet food, kibble, wet food, cat litter, kitty litter, litter tray,
            poo bags, dog treats, cat treats, pet treats, dental sticks, flea treatment, wormer,
            worming, tick treatment, pet shampoo, pet bed, collar, leash, lead, bird seed, fish food,
            hay, rabbit food, chew toy, catnip, scratching post
        """,
        Aisle.SAVOURY to """
            rice, pasta, noodle, couscous, quinoa, spaghetti, penne, fusilli, linguine, tagliatelle,
            macaroni, lasagne, risotto, polenta, breadcrumbs, panko, salt, black pepper, white pepper,
            stock, broth, bouillon, soup, canned, tinned, beans, lentil, chickpea, tomato paste,
            tomato sauce, passata, chopped tomatoes, coconut milk, olive oil, vegetable oil,
            coconut oil, sesame oil, oil, vinegar, soy sauce, fish sauce, worcestershire, hot sauce,
            sauce, ketchup, mustard, mayonnaise, mayo, olive, caper, pickle, gherkin, relish, chutney,
            spice, cinnamon, cumin, paprika, turmeric, oregano, sumac, cayenne, nutmeg, clove,
            cardamom, coriander, curry powder, chili powder, red pepper flakes, chips, crisps, popcorn,
            nuts, peanut, almond, cashew, walnut, cracker, pretzel
        """,
        Aisle.SWEET to """
            flour, sugar, icing sugar, baking powder, baking soda, yeast, cornflour, cornstarch,
            honey, maple syrup, jam, peanut butter, nutella, condensed milk, evaporated milk, coffee,
            tea, cocoa, vanilla, oats, cereal, biscuit, cookie, chocolate, candy, sweets, gummy,
            dried fruit, raisin, trail mix, granola bar
        """,
        Aisle.DRINKS to """
            juice, orange juice, apple juice, water, soda, cola, lemonade, beer, wine, spirits,
            whisky, vodka, gin, rum, sparkling water, tonic, kombucha, smoothie, cordial, squash drink
        """,
        Aisle.FROZEN to """
            ice cream, ice lolly, ice cubes, fish fingers, sorbet
        """,
    )

    /** Un article qui porte l'un de ces mots est aux surgelés, quoi qu'il soit. */
    const val FROZEN_MARKERS = "surgelé, surgelée, congelé, congelée, frozen"
}
